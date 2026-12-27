package dev.starbridge.qa.station;

import com.google.gson.JsonParser;
import dev.starbridge.compat.legacy.LegacyApis;
import dev.starbridge.compat.legacy.LegacyContract;
import dev.starbridge.compat.rocketry.RocketRouting;
import dev.starbridge.station.StationLink;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;

import java.nio.file.Files;
import java.util.Map;

import static dev.starbridge.qa.station.StationVoyageQa.require;

/** The second start: the orbit and the landing sites must come back from disk. */
final class SavedStation {
    /** A legacy world number that nothing registers. */
    static final int NO_WORLD = 4242;

    private SavedStation() {}

    static boolean check(MinecraftServer server, Map<String, Object> proof) throws Exception {
        var flown = JsonParser.parseString(Files.readString(StationVoyageQa.FLOWN)).getAsJsonObject();
        require(flown.get("result").getAsString().equals("PASS"), "The voyage has to pass before its save is checked");
        var station = StationLink.stationAt(BlockPos.of(flown.get("helm").getAsLong()))
                .orElseThrow(() -> new IllegalStateException("Advanced Rocketry lost the station"));
        proof.put("station", station.id());
        proof.put("orbiting", station.orbiting());
        require(station.id() == flown.get("station").getAsInt(), "Another station is at the helm: " + station.id());
        require(station.orbiting() == flown.get("marsWorld").getAsInt(), "The station came back orbiting " + station.orbiting() + " instead of Mars");
        Object stranded = NativeRocket.call(LegacyContract.invoke(LegacyApis.SPACE_MANAGER, null), "getSpaceStation", flown.get("strandedStation").getAsInt());
        proof.put("strandedOrbiting", LegacyContract.invoke(LegacyApis.STATION_ORBITING, stranded));
        require(proof.get("strandedOrbiting").equals(0), "A station still orbits a world that does not exist");
        for (String port : new String[] {"moon", "home", "mars"}) {
            int world = flown.get(port + "World").getAsInt();
            var site = RocketRouting.site(server, station.id(), world);
            proof.put(port + "Site", String.valueOf(site));
            require(BlockPos.of(flown.get(port + "Site").getAsLong()).equals(site), "Landing site for " + port + " was not saved: " + site);
        }
        return true;
    }
}
