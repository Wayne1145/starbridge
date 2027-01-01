package dev.starbridge.compat.rocketry;

import dev.starbridge.compat.galacticraft.CelestialPort;
import dev.starbridge.compat.galacticraft.OriginalStarMap;
import dev.starbridge.compat.legacy.LegacyContract;
import dev.starbridge.station.StationLink;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static dev.starbridge.compat.legacy.LegacyApis.*;
import static dev.starbridge.compat.legacy.LegacyContract.invoke;

/**
 * Operator-only probes of Advanced Rocketry's own space stations and rockets. They check, in a
 * real game, whether a station can orbit a Galacticraft-family world and whether an unchanged
 * rocket can fly there, before Starbridge builds its station flight on those calls.
 */
public final class StationProbe {
    private StationProbe() {}

    /** Station under the player, or the stations orbiting the player's world. */
    public static List<String> info(ServerPlayer player) throws ReflectiveOperationException {
        var lines = new ArrayList<String>();
        Object manager = invoke(SPACE_MANAGER, null);
        int here = legacyId(player);
        int space = (int) LegacyContract.get(SPACE_DIM_ID, null);
        lines.add("World " + player.level().dimension().location() + " (legacy " + here + "), AR space dimension " + space);
        if (here == space) {
            Object station = invoke(STATION_AT, manager, player.getBlockX(), player.getBlockZ());
            if (station == null) lines.add("No station at this position.");
            else lines.add(describe(player, station));
        } else {
            var orbiting = (List<?>) invoke(STATIONS_ORBITING, manager, here);
            if (orbiting == null || orbiting.isEmpty()) lines.add("No station orbits this world.");
            else for (Object station : orbiting) lines.add(describe(player, station));
        }
        return lines;
    }

    /** Moves the station under the player into orbit of a star-map destination at once. */
    public static String orbit(ServerPlayer player, String port) throws ReflectiveOperationException {
        int target = portId(player, port);
        Object manager = invoke(SPACE_MANAGER, null);
        if (legacyId(player) != (int) LegacyContract.get(SPACE_DIM_ID, null))
            throw new IllegalStateException("Stand on a space station first.");
        Object station = invoke(STATION_AT, manager, player.getBlockX(), player.getBlockZ());
        if (station == null) throw new IllegalStateException("No station at this position.");
        StationLink.enterOrbit(station, target);
        return "Moved: " + describe(player, station);
    }

    /**
     * Points the ridden rocket's blank guidance computer at a star-map destination. Advanced
     * Rocketry reads it again when the rocket reaches orbit, so the rocket flies there by itself.
     */
    public static String target(ServerPlayer player, String port) throws ReflectiveOperationException {
        int target = portId(player, port);
        Object rocket = player.getVehicle() == null ? null : OriginalRocketApi.rocket(player.getVehicle());
        if (rocket == null) throw new IllegalStateException("Sit in an Advanced Rocketry rocket first.");
        Object computer = OriginalRocketApi.call(LegacyContract.get(ROCKET_STORAGE, rocket), "getGuidanceComputer");
        if (computer == null) throw new IllegalStateException("This rocket has no guidance computer.");
        Object chip = computer.getClass().getMethod("func_70301_a", int.class).invoke(computer, 0);
        if (chip != null) throw new IllegalStateException("Take the chip out of the guidance computer first.");
        Object position = LegacyContract.create(NEW_VECTOR, (float) player.getX(), (float) player.getY(), (float) player.getZ());
        invoke(GUIDANCE_FALLBACK, computer, target, position);
        return "Rocket guidance set to legacy dimension " + target + " (" + port + "); it was heading to "
                + LegacyContract.get(ROCKET_DESTINATION, rocket) + ", in orbit: " + invoke(ROCKET_IN_ORBIT, rocket);
    }

    public static List<String> ports(ServerPlayer player) {
        return List.copyOf(OriginalStarMap.ports(player.server).keySet());
    }

    private static String describe(ServerPlayer player, Object station) throws ReflectiveOperationException {
        int orbiting = (int) invoke(STATION_ORBITING, station);
        return "Station " + invoke(STATION_ID, station) + ": orbits " + orbiting + " (" + portName(player, orbiting)
                + "), heading to " + invoke(STATION_DESTINATION, station) + ", free landing pad: " + invoke(STATION_FREE_PAD, station);
    }

    private static int legacyId(ServerPlayer player) {
        return CelestialPort.legacyId(player.level().dimension())
                .orElseThrow(() -> new IllegalStateException("This world has no 1.7.10 dimension number."));
    }

    private static int portId(ServerPlayer player, String key) {
        CelestialPort port = OriginalStarMap.ports(player.server).get(key);
        if (port == null) throw new IllegalArgumentException("Unknown destination " + key);
        return CelestialPort.legacyId(port.dimension())
                .orElseThrow(() -> new IllegalStateException(key + " has no loaded 1.7.10 dimension."));
    }

    private static String portName(ServerPlayer player, int legacyId) {
        for (Map.Entry<String, CelestialPort> e : OriginalStarMap.ports(player.server).entrySet())
            if (CelestialPort.legacyId(e.getValue().dimension()).orElse(Integer.MIN_VALUE) == legacyId) return e.getKey();
        return "not on the star map";
    }
}
