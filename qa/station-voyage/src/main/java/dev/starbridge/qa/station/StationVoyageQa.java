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
 * route and saves; {@code =reopen} starts the saved world again and checks what survived.
 */
@Mod("starbridgestationvoyageqa")
public final class StationVoyageQa {
    static final Path FLOWN = Path.of("station-voyage-fly.json");
    private static final Path MARKER = Path.of("starbridge-disposable-station.fixture");
    private final String mode = System.getProperty("starbridge.stationVoyageQa", "");
    private final Map<String, Object> proof = new LinkedHashMap<>();
    private final StationFlight flight = new StationFlight(proof);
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
            if (mode.equals("fly") ? flight.tick(server) : SavedStation.check(server, proof)) finish(server, null);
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

    static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
