package dev.starbridge.qa.habitat;

import com.google.gson.Gson;
import com.mojang.blaze3d.platform.InputConstants;
import dev.starbridge.client.ChartScreen;
import dev.starbridge.orbit.LandingMap;
import dev.starbridge.orbit.OrbitWire;
import dev.starbridge.station.StationLink;
import dev.starbridge.voyage.VoyageNetwork;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A creative pilot flies a space station to the Moon and to Mars, and at both rides the native rocket down and back.
 * The station then visits every world on the star map for a picture, and the world is closed and opened again with the
 * station at Mars, where the pilot repeats the ride in survival. A Galacticraft rocket finally flies from the Earth to the Moon.
 * {@link StationCamp} furnishes the station.
 */
public final class CreativeFlightJourney {
    static final Path MARKER = Path.of("starbridge-creative-flight.fixture");
    private static final Path RESULT = Path.of("creative-flight-client.json");
    private static final String MOON = "retrofit:legacy_dim_-28";
    private static final String GC_ROCKET = "galacticraftcore:item.spaceship";
    private static final ResourceLocation AR_ROCKET = ResourceLocation.parse("advancedrocketry:rocket");
    private static final List<String> ROUTE = List.of("moon", "mars");
    /** Chart positions tried in turn; terrain decides which of them is clear. */
    private static final int[][] SITES = {{40, 40}, {120, -80}, {-160, 60}, {200, 200}, {-240, -200}, {0, 300}, {320, 0}, {-60, -340}};

    private enum Step {
        STATION, CHART, PICK, CRUISE, FLIGHT, LANDING, SITE, CONFIRM, ORBIT, WALK, BOARD, IGNITE, DOWN, UP, LEAVE, TOUR, REOPEN, REOPENED,
        GC_PAD, GC_TAKE, GC_PLACE, GC_BOARD, GC_IGNITE, GC_FLY, GC_SELECT, GC_LAND
    }

    private static final Map<String, Object> observations = new LinkedHashMap<>();
    private static final List<String> flown = new ArrayList<>(), shots = new ArrayList<>();
    private static Step step = Step.STATION;
    /** {@code mark} is when this step last did something, 0 before that. */
    private static int since, waitUntil, mark, site, knownFor;
    private static boolean gcFlew, inventoryClosed;
    private static List<String> tour;

    private CreativeFlightJourney() {}

    static void client(Minecraft mc, int ticks) throws Exception {
        if (StationCamp.registered && !StationCamp.clientKnows && ++knownFor == 20) StationCamp.clientKnows = true;
        if (Files.isRegularFile(RESULT) || !StationCamp.ready || ticks < waitUntil) return;
        var p = mc.player;
        var sc = mc.screen;
        var leg = StationCamp.leg;
        if (since == 0) since = ticks;
        int age = ticks - since;
        // A rocket hovers in orbit for 25 seconds and then takes over a minute to come down.
        int limit = step == Step.DOWN || step == Step.UP ? 6000 : 2100;
        if (age == limit - 60) HabitatClient.snap(mc, "stalled");
        if (age > limit) {
            report(mc, sc);
            throw new IllegalStateException("Flight stalled in " + step + (leg == null ? "" : " toward " + leg.target) + ": " + sc);
        }
        if (ticks % 60 == 0) report(mc, sc);
        switch (step) {
            case STATION -> {
                if (sc != null || !StationLink.inSpace(mc.level)) return;
                aim(mc, Vec3.atCenterOf(StationCamp.station.pad().offset(1, 2, 1)));
                if (age < 100) return;
                shoot(mc, "station");
                StationCamp.leg = new StationCamp.Leg(ROUTE.get(0));
                next(Step.CHART, ticks, 5);
            }
            case CHART -> {
                if (sc instanceof ChartScreen) {
                    if (!inventoryClosed) closeWithInventoryKey(mc, sc);
                    else next(Step.PICK, ticks, 10);
                } else if (sc == null) {
                    aim(mc, Vec3.atCenterOf(StationCamp.station.helm()));
                    if (age % 20 == 10) KeyMapping.click(mc.options.keyUse.getKey());
                }
            }
            case PICK -> {
                if (mark == 0) {
                    if (HabitatClient.click(sc, "route.starbridge." + leg.target)) mark = ticks;
                } else if (ticks - mark > 15 && active(sc, "nav.starbridge.cruise")) {
                    shoot(mc, leg.target + "-chart");
                    next(Step.CRUISE, ticks, 2);
                }
            }
            case CRUISE -> { if (HabitatClient.click(sc, "nav.starbridge.cruise")) next(Step.FLIGHT, ticks, 5); }
            case FLIGHT -> {
                if (!leg.approach) return;
                if (mark == 0) mark = ticks;
                if (ticks - mark < 20) return;
                shoot(mc, leg.target + "-approach");
                site = 0;
                next(Step.LANDING, ticks, 2);
            }
            case LANDING -> { if (HabitatClient.click(sc, "orbit.starbridge.landing")) next(Step.SITE, ticks, 10); }
            case SITE -> {
                if (mark == 0) {
                    pickSite(sc, leg);
                    mark = ticks;
                } else if (refused(sc)) {
                    nextSite(sc);
                    mark = 0;
                } else if (ticks - mark > 15 && active(sc, "orbit.starbridge.touchdown")) next(Step.CONFIRM, ticks, 10);
            }
            case CONFIRM -> {
                if (mark == 0) {
                    shoot(mc, leg.target + "-site");
                    if (HabitatClient.click(sc, "orbit.starbridge.touchdown")) mark = ticks;
                } else if (leg.arrived && sc == null) next(Step.ORBIT, ticks, 5);
                else if (!leg.arrived && refused(sc)) { // Confirming scans the site again and may find a creature there.
                    nextSite(sc);
                    next(Step.SITE, ticks, 2);
                }
            }
            case ORBIT -> {
                aim(mc, rocket(mc).getBoundingBox().getCenter());
                if (age < 20) return;
                shoot(mc, leg.name + "-orbit");
                next(Step.WALK, ticks, 2);
            }
            // The north-west corner of the pad, between the builder and the tower.
            case WALK -> { if (walk(mc, rocket(mc).position().add(-2.2, 0, -2.2), .5) && leg.aimed) next(Step.BOARD, ticks, 5); }
            case BOARD -> {
                if (!p.isPassenger()) {
                    aim(mc, rocket(mc).getBoundingBox().getCenter());
                    if (age % 40 == 10 && mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == rocket(mc)) {
                        HabitatClient.log("Right-clicked the rocket");
                        KeyMapping.click(mc.options.keyUse.getKey());
                    }
                } else if (settled(mc, ticks, 20)) {
                    HabitatClient.log("Boarded the rocket bound for " + leg.name);
                    shoot(mc, leg.name + "-boarded");
                    next(Step.IGNITE, ticks, 5);
                }
            }
            case IGNITE -> {
                if (age == 5) jumpKey(mc, true);
                if (age == 10) jumpKey(mc, false);
                if (leg.flying) {
                    jumpKey(mc, false);
                    HabitatClient.log("The rocket left " + (leg.landed.isEmpty() ? "the station for " : "") + leg.name);
                    next(leg.landed.isEmpty() ? Step.DOWN : Step.UP, ticks, 5);
                } else if (age == 100) {
                    throw new IllegalStateException("The jump key did not launch the rocket");
                }
            }
            case DOWN -> {
                if (leg.landed.isEmpty() || !p.isPassenger() || !settled(mc, ticks, 60)) return;
                shoot(mc, leg.name + "-landed");
                next(Step.IGNITE, ticks, 5);
            }
            case UP -> {
                if (leg.returned.isEmpty() || !StationLink.inSpace(mc.level) || !settled(mc, ticks, 60)) return;
                shoot(mc, leg.name + "-returned");
                next(Step.LEAVE, ticks, 5);
            }
            case LEAVE -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.keyShift.setDown(p.isPassenger());
                if (p.isPassenger() || !walk(mc, Vec3.atBottomCenterOf(StationCamp.station.helm().south()), .7)) return;
                HabitatClient.log("Walked back to the helm from " + leg.name);
                flown.add(leg.name);
                observations.put(leg.name, Map.of("clicked", leg.clicked == null ? "" : leg.clicked, "site", leg.site, "fare", leg.fare,
                        "rocketLanded", leg.landed, "rocketReturned", leg.returned, "health", p.getHealth()));
                boolean onward = flown.size() < ROUTE.size();
                StationCamp.leg = onward ? new StationCamp.Leg(ROUTE.get(flown.size())) : null;
                StationCamp.galacticraft = flown.size() > ROUTE.size();
                next(onward ? Step.CHART : StationCamp.galacticraft ? Step.GC_PAD : Step.TOUR, ticks, 10);
            }
            case TOUR -> {
                if (tour == null) {
                    tour = new ArrayList<>(mc.getSingleplayerServer().submit(() -> StationCamp.destinations(mc.getSingleplayerServer())).join());
                    tour.remove("mars");
                    tour.add("mars"); // Last, because the station has to be there when the world is closed.
                    StationCamp.visit = tour.get(0);
                }
                // North over the near edge of the deck, down to the world below.
                aim(mc, p.getEyePosition().add(0, -.45, -1));
                if (!StationCamp.visit.equals(StationCamp.visiting)) return;
                if (mark == 0) mark = ticks;
                if (ticks - mark < 20) return;
                HabitatClient.snap(mc, "world-" + StationCamp.visit);
                int seen = tour.indexOf(StationCamp.visit) + 1;
                if (seen < tour.size()) StationCamp.visit = tour.get(seen);
                next(seen < tour.size() ? Step.TOUR : Step.REOPEN, ticks, 2);
            }
            case REOPEN -> {
                observations.put("worlds", new java.util.TreeMap<>(StationCamp.worlds));
                StationCamp.expectReopening(mc.getSingleplayerServer());
                next(Step.REOPENED, ticks, 20);
                mc.level.disconnect(); // What the pause menu's button does.
                mc.clearLevel(new net.minecraft.client.gui.screens.GenericDirtMessageScreen(
                        net.minecraft.network.chat.Component.translatable("menu.savingLevel")));
                mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
                mc.createWorldOpenFlows().loadLevel(mc.screen, "Habitat");
            }
            case REOPENED -> {
                if (!StationCamp.reopened || sc != null || !StationLink.inSpace(mc.level) || mc.gameMode.hasInfiniteItems()) return;
                HabitatClient.log("Reopened the world with the station at Mars, in survival");
                next(Step.ORBIT, ticks, 40);
            }
            case GC_PAD -> { if (StationCamp.galacticraftReady && mc.level.dimension() == Level.OVERWORLD) next(Step.GC_TAKE, ticks, 40); }
            case GC_TAKE -> { if (take(mc, GC_ROCKET, 4, 4)) next(Step.GC_PLACE, ticks, 8); }
            case GC_PLACE -> {
                if (p.getInventory().selected != 4) {
                    p.getInventory().selected = 4;
                    return;
                }
                HabitatClient.log("Used pre-fueled rocket on original pad " + mc.level.getBlockState(StationCamp.GC_PAD));
                use(mc, StationCamp.GC_PAD);
                next(Step.GC_BOARD, ticks, 15);
            }
            case GC_BOARD -> {
                for (var e : mc.level.entitiesForRendering()) {
                    var id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
                    if (id.getNamespace().equals("galacticraftcore") && e.distanceToSqr(p) < 49
                            && (id.getPath().contains("rocket") || id.getPath().contains("spaceship"))) {
                        HabitatClient.log("Boarding original entity " + id);
                        mc.gameMode.interact(p, e, InteractionHand.MAIN_HAND);
                        next(Step.GC_IGNITE, ticks, 10);
                        break;
                    }
                }
            }
            case GC_IGNITE -> {
                if (p.isPassenger()) {
                    KeyMapping.set(mc.options.keyJump.getKey(), true);
                    next(Step.GC_FLY, ticks, 6);
                }
            }
            case GC_FLY -> {
                // A second press confirms launch without a parachute in the original mod.
                KeyMapping.set(mc.options.keyJump.getKey(), age >= 18 && age < 24);
                if (p.isPassenger() && p.getY() > 197) gcFlew = true;
                if (sc != null && sc.getClass().getName().equals("retrofit.forge.client.LegacyPlainScreen")) {
                    next(Step.GC_SELECT, ticks, 60);
                }
            }
            case GC_SELECT -> {
                if (sc != null && sc.getClass().getName().equals("retrofit.forge.client.LegacyPlainScreen")) {
                    flyToMoon(mc, sc, age);
                    if (age >= 160) next(Step.GC_LAND, ticks, 6);
                }
            }
            case GC_LAND -> {
                if (gcFlew && sc == null && mc.level.dimension().location().toString().equals(MOON)
                        && p.onGround() && p.getY() < 180) {
                    shoot(mc, "galacticraft-moon");
                    observations.put("flown", flown);
                    observations.put("gcRocketLandedOn", MOON);
                    observations.put("creative", p.isCreative());
                    observations.put("survivalHits", new java.util.TreeSet<>(StationCamp.hits));
                    observations.put("slowTicks", new ArrayList<>(StationCamp.slowTicks));
                    observations.put("inventoryClose", inventoryClosed);
                    observations.put("pass", true);
                    Files.writeString(RESULT, new Gson().toJson(observations));
                }
            }
        }
    }

    static String stepName() { return step + (StationCamp.leg == null ? "" : " " + StationCamp.leg.name); }

    /** Confirms what the game asks before it opens the saved world. */
    static void reopening(Minecraft mc) throws Exception {
        if (step != Step.REOPENED || mc.screen == null) return;
        for (String key : List.of("selectWorld.backupJoinSkipButton", "gui.proceed", "gui.yes")) if (HabitatClient.click(mc.screen, key)) return;
    }

    private static void report(Minecraft mc, Screen sc) throws Exception {
        Files.writeString(Path.of("creative-flight-live.json"), new Gson().toJson(Map.of("step", step, "screen", String.valueOf(sc),
                "dimension", mc.level.dimension().location().toString(), "position", mc.player.position().toString(),
                "vehicle", String.valueOf(mc.player.getVehicle()), "crosshair", String.valueOf(mc.hitResult), "observations", observations,
                "station", StationCamp.status, "chart", chart(sc))));
    }

    /** What the open star chart was told about this trip's destination. */
    private static String chart(Screen sc) throws ReflectiveOperationException {
        if (!(sc instanceof ChartScreen) || StationCamp.leg == null) return "";
        var field = ChartScreen.class.getDeclaredField("data");
        field.setAccessible(true);
        var chart = (VoyageNetwork.Chart) field.get(sc);
        return "energy " + chart.energy() + ", " + chart.ship() + ", " + chart.ports().stream().filter(row -> row.id().equals(StationCamp.leg.target)).toList();
    }

    private static void next(Step following, int ticks, int wait) throws Exception {
        step = following;
        since = ticks;
        waitUntil = ticks + wait;
        mark = 0;
        HabitatClient.log("Creative flight reached " + step);
    }

    private static void shoot(Minecraft mc, String name) {
        if (!shots.contains(name)) shots.add(name);
        HabitatClient.snap(mc, String.format(java.util.Locale.ROOT, "%02d-%s", shots.indexOf(name) + 1, name));
    }

    /** Looks at the seated pilot from behind; true once that view has been drawn for {@code wait} ticks. */
    private static boolean settled(Minecraft mc, int ticks, int wait) {
        if (mark == 0) {
            mark = ticks;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.setXRot(25);
        }
        return ticks - mark >= wait;
    }

    private static void aim(Minecraft mc, Vec3 at) {
        mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, at);
    }

    /** Holds the walk key toward {@code goal}, and jump against an edge, until within {@code reach} of it. */
    private static boolean walk(Minecraft mc, Vec3 goal, double reach) {
        var p = mc.player;
        boolean there = Math.hypot(goal.x - p.getX(), goal.z - p.getZ()) < reach;
        aim(mc, new Vec3(goal.x, p.getEyeY(), goal.z));
        mc.options.keyUp.setDown(!there);
        mc.options.keyJump.setDown(!there && p.horizontalCollision && p.onGround());
        return there;
    }

    private static void jumpKey(Minecraft mc, boolean down) {
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), mc.options.keyJump.getKey().getValue(), 0,
                down ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE, 0);
    }

    private static Entity rocket(Minecraft mc) {
        for (var e : mc.level.entitiesForRendering())
            if (AR_ROCKET.equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()))) return e;
        throw new IllegalStateException("The client sees no Advanced Rocketry rocket");
    }

    private static void closeWithInventoryKey(Minecraft mc, Screen sc) {
        var mapping = mc.options.keyInventory;
        var old = mapping.getKey();
        int key = GLFW.GLFW_KEY_I;
        mapping.setKey(InputConstants.Type.KEYSYM.getOrCreate(key));
        var pressed = new net.minecraftforge.client.event.ScreenEvent.KeyPressed.Pre(sc, key, 0, 0);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(pressed);
        mapping.setKey(old);
        if (mc.screen != null || !pressed.isCanceled()) throw new IllegalStateException("Rebound inventory key did not close the star chart");
        inventoryClosed = true;
    }

    private static boolean active(Screen sc, String key) {
        return sc != null && sc.children().stream().anyMatch(child -> child instanceof Button b && b.active
                && b.getMessage().getContents() instanceof TranslatableContents t && key.equals(t.getKey()));
    }

    private static void pickSite(Screen sc, StationCamp.Leg leg) throws Exception {
        int size = orbitScreen(sc, "mapSize");
        double x = LandingMap.pixel(SITES[site][0], size) + .5, z = LandingMap.pixel(SITES[site][1], size) + .5;
        leg.clicked = new int[] {LandingMap.coordinate(x, size), LandingMap.coordinate(z, size)};
        double left = orbitScreen(sc, "mapLeft") + x, top = orbitScreen(sc, "mapTop") + z;
        sc.mouseClicked(left, top, 0);
        sc.mouseReleased(left, top, 0);
        HabitatClient.log("Clicked the landing chart of " + leg.target);
    }

    private static int orbitScreen(Screen sc, String method) throws ReflectiveOperationException {
        var measure = sc.getClass().getDeclaredMethod(method);
        measure.setAccessible(true);
        return (int) measure.invoke(sc);
    }

    private static OrbitWire.Clearance clearance(Screen sc) throws ReflectiveOperationException {
        if (sc == null) return null;
        var field = sc.getClass().getDeclaredField("landingSite");
        field.setAccessible(true);
        var answer = (OrbitWire.Site) field.get(sc);
        return answer == null ? null : answer.clearance();
    }

    private static boolean refused(Screen sc) throws ReflectiveOperationException {
        var answer = clearance(sc);
        return answer != null && answer != OrbitWire.Clearance.PENDING && answer != OrbitWire.Clearance.CLEAR;
    }

    private static void nextSite(Screen sc) throws Exception {
        HabitatClient.log("Refused landing site " + SITES[site][0] + ", " + SITES[site][1] + ": " + clearance(sc));
        if (++site == SITES.length) throw new IllegalStateException("No clear landing site");
    }

    private static void use(Minecraft mc, BlockPos pos) {
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos).add(0, .5, 0), Direction.UP, pos, false));
    }

    private static boolean take(Minecraft mc, String item, int meta, int hotbar) throws Exception {
        if (mc.screen == null) {
            KeyMapping.click(mc.options.keyInventory.getKey());
            return false;
        }
        if (!(mc.screen instanceof CreativeModeInventoryScreen creative)) return false;
        var id = ResourceLocation.parse(item);
        var desired = net.minecraft.world.item.CreativeModeTabs.tabs().stream()
                .flatMap(tab -> tab.getDisplayItems().stream())
                .filter(s -> is(s, id, meta)).findFirst().orElseThrow(() -> new IllegalStateException("Not in creative: " + item));
        if (is(mc.player.getInventory().getItem(hotbar), id, meta)) {
            creative.onClose();
            HabitatClient.log("Took " + item + " from creative inventory");
            return true;
        }
        var chat = mc.options.keyChat.getKey().getValue();
        creative.keyPressed(chat, 0, 0);
        creative.keyReleased(chat, 0, 0);
        creative.keyPressed(GLFW.GLFW_KEY_A, 0, GLFW.GLFW_MOD_CONTROL);
        for (char character : desired.getHoverName().getString().toCharArray()) creative.charTyped(character, 0);
        var slot = creative.getMenu().slots.stream().limit(45).filter(s -> is(s.getItem(), id, meta))
                .findFirst().orElseThrow(() -> new IllegalStateException("Creative search missed " + desired.getHoverName().getString()));
        click(creative, slot.x, slot.y);
        click(creative, 9 + hotbar * 18, 112);
        return false;
    }

    private static void click(CreativeModeInventoryScreen screen, int x, int y) {
        double sx = screen.getGuiLeft() + x + 7, sy = screen.getGuiTop() + y + 7;
        screen.mouseClicked(sx, sy, 0);
        screen.mouseReleased(sx, sy, 0);
    }

    private static boolean is(ItemStack stack, ResourceLocation id, int meta) {
        return !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(id)
                && (stack.getTag() == null ? 0 : stack.getTag().getInt("LegacyMeta")) == meta;
    }

    /** Clicks the Earth, then the Moon below it, then the launch button, as they are listed on the original map. */
    private static void flyToMoon(Minecraft mc, Screen screen, int age) throws Exception {
        var unwrap = screen.getClass().getDeclaredMethod("legacyScreen");
        unwrap.setAccessible(true);
        var legacy = unwrap.invoke(screen);
        var loader = legacy.getClass().getClassLoader();
        var chart = loader.loadClass("micdoodle8.mods.galacticraft.core.client.gui.screen.GuiCelestialSelection");
        if (!chart.isInstance(legacy)) throw new IllegalStateException("Unexpected native flight screen: " + legacy.getClass());
        var bodies = loader.loadClass("micdoodle8.mods.galacticraft.core.GalacticraftCore");
        Object earth = bodies.getField("planetOverworld").get(null), moon = bodies.getField("moonMoon").get(null);
        int edge = (int) field(chart, "BORDER_WIDTH", null) + (int) field(chart, "BORDER_EDGE_WIDTH", null);
        // Choosing the Moon makes the Earth the head of the list, so look the Earth up only before that.
        if (age == 60 || age == 100) {
            int row = listed(chart, legacy, field(chart, "selectedParent", legacy), earth);
            if (age == 100) row += 1 + listed(chart, legacy, earth, moon);
            click(screen, edge + 30, edge + 56 + 14 * row);
        }
        if (age != 160) return;
        if (field(chart, "selectedBody", legacy) != moon) throw new IllegalStateException("The clicks on the original map did not select the Moon");
        HabitatClient.log("Clicked the Moon on the original Galacticraft map");
        shoot(mc, "galacticraft-destination");
        click(screen, screen.width - edge - 40, edge + 6);
    }

    private static int listed(Class<?> chart, Object legacy, Object parent, Object body) throws ReflectiveOperationException {
        var children = chart.getDeclaredMethod("getChildren", Object.class);
        children.setAccessible(true);
        int row = ((List<?>) children.invoke(legacy, parent)).indexOf(body);
        if (row < 0) throw new IllegalStateException(body + " is not on the original map below " + parent);
        return row;
    }

    private static Object field(Class<?> type, String name, Object of) throws ReflectiveOperationException {
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(of);
    }

    private static void click(Screen screen, int x, int y) {
        screen.mouseClicked(x, y, 0);
        screen.mouseReleased(x, y, 0);
    }
}
