package dev.starbridge.qa.station;

import dev.starbridge.compat.legacy.LegacyContract;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static dev.starbridge.qa.station.NativeRocket.call;
import static dev.starbridge.qa.station.NativeRocket.require;

/** What the install guide tells a survival player to wear outside. */
public final class SpaceSuit {
    private static final Map<EquipmentSlot, String> PIECES = Map.of(EquipmentSlot.HEAD, "helmet", EquipmentSlot.CHEST, "plate",
            EquipmentSlot.LEGS, "leg", EquipmentSlot.FEET, "boots");

    private SpaceSuit() {}

    /** Puts on Galacticraft's mask, gear and two full tanks, and the GalaxySpace suit sealed. */
    public static void wear(ServerPlayer player) throws ReflectiveOperationException {
        Object mirror = Class.forName("retrofit.forge.world.LegacyPlayers").getMethod("mirror", Player.class, boolean.class).invoke(null, player, true);
        var realm = LegacyContract.retrofitGameLoader();
        var stack = realm.loadClass("net.minecraft.item.ItemStack");
        var make = stack.getConstructor(realm.loadClass("net.minecraft.item.Item"), int.class, int.class);
        var stats = realm.loadClass("micdoodle8.mods.galacticraft.core.entities.player.GCPlayerStats");
        var original = realm.loadClass("net.minecraft.entity.player.EntityPlayerMP");
        Object slots = stats.getField("extendedInventory").get(stats.getMethod("get", original).invoke(null, mirror));
        var put = slots.getClass().getMethod("func_70299_a", int.class, stack);
        var items = realm.loadClass("micdoodle8.mods.galacticraft.core.items.GCItems");
        String[] gear = {"oxMask", "oxygenGear", "oxTankHeavy", "oxTankHeavy"};
        for (int i = 0; i < gear.length; i++) put.invoke(slots, i, make.newInstance(items.getField(gear[i]).get(null), 1, 0));

        var seal = ForgeRegistries.ENCHANTMENTS.getValue(ResourceLocation.parse("retrofit:spacebreathing"));
        for (var piece : PIECES.entrySet()) {
            var worn = new ItemStack(ForgeRegistries.ITEMS.getValue(ResourceLocation.parse("galaxyspace:item.spacesuit_" + piece.getValue())));
            require(!worn.isEmpty() && seal != null, "No GalaxySpace suit to wear: " + piece.getValue());
            worn.enchant(seal, 1); // What the chemical reactor's recipe does.
            player.setItemSlot(piece.getKey(), worn);
        }
    }

    /** The reactor's recipes that end in a piece of the suit. */
    static List<String> sealingRecipes() throws ReflectiveOperationException {
        var realm = LegacyContract.retrofitGameLoader();
        var machines = realm.loadClass("zmaster587.libVulpes.recipe.RecipesMachine");
        var reactor = realm.loadClass("zmaster587.advancedRocketry.tile.multiblock.machine.TileChemicalReactor");
        var recipes = (List<?>) machines.getMethod("getRecipes", Class.class).invoke(machines.getMethod("getInstance").invoke(null), reactor);
        var found = new ArrayList<String>();
        found.add(recipes.size() + " recipes");
        for (Object recipe : recipes) for (Object out : (List<?>) call(recipe, "getOutput"))
            if (String.valueOf(out).toLowerCase(java.util.Locale.ROOT).contains("suit"))
                found.add(call(recipe, "getIngredients") + " -> " + out + call(out, "func_77978_p"));
        return found;
    }
}
