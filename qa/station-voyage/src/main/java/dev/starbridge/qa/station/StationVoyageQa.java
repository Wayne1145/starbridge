package dev.starbridge.qa.station;

import com.google.gson.GsonBuilder;
import dev.starbridge.Starbridge;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Dedicated-server check of the station voyage. {@code -Dstarbridge.stationVoyageQa=fly} flies the
 * route and saves; {@code =reopen} starts the saved world again and checks what survived. {@code =crew} flies
 * two vulnerable survival players in a world of its own, {@code =seats} leaves and rejoins in every original vehicle,
 * and {@code =faults} checks what goes wrong around the helm. {@code =storm} presses everything in random order and stops
 * in the middle of a voyage, which {@code =resume} finishes.
 */
@Mod("starbridgestationvoyageqa")
public final class StationVoyageQa {
    static final Path FLOWN = Path.of("station-voyage-fly.json");
    private static final Path MARKER = Path.of("starbridge-disposable-station.fixture");
    private final String mode = System.getProperty("starbridge.stationVoyageQa", "");
    private final Map<String, Object> proof = new LinkedHashMap<>();
    private final StationFlight flight = new StationFlight(proof);
    private final CrewVoyage crew = new CrewVoyage(proof);
    private final SeatCheck seats = new SeatCheck(proof);
    private final HelmFaults faults = new HelmFaults(proof);
    private final PacketStorm storm = new PacketStorm(proof);
    private final MoonMonsters monsters = new MoonMonsters(proof);
    private boolean done;

    public StationVoyageQa() {
        if (!mode.isEmpty()) MinecraftForge.EVENT_BUS.addListener(this::tick);
    }

    private void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || done) return;
        var server = event.getServer();
        try {
            if (!server.isDedicatedServer() || !Files.exists(MARKER))
                throw new IllegalStateException("Only runs in a disposable server copy with " + MARKER);
            boolean passed = switch (mode) {
                case "fly" -> flight.tick(server);
                case "crew" -> crew.tick(server);
                case "seats" -> seats.tick(server);
                case "faults" -> faults.tick(server);
                case "monsters" -> monsters.tick(server);
                case "storm" -> storm.storm(server);
                case "resume" -> storm.resume(server);
                default -> SavedStation.check(server, proof);
            };
            if (passed) finish(server, null);
        } catch (Throwable failure) {
            finish(server, failure);
        }
    }

    private void finish(MinecraftServer server, Throwable failure) {
        done = true;
        proof.put("result", failure == null ? "PASS" : "FAIL " + failure);
        if (failure == null) Starbridge.LOGGER.info("STATION_VOYAGE {} PASS", mode);
        else Starbridge.LOGGER.error("STATION_VOYAGE {} FAIL", mode, failure);
        try {
            Files.writeString(Path.of("station-voyage-" + mode + ".json"), new GsonBuilder().setPrettyPrinting().create().toJson(proof));
        } catch (java.io.IOException unwritable) {
            Starbridge.LOGGER.error("Cannot write the station voyage result", unwritable);
        }
        server.halt(false);
    }
}
