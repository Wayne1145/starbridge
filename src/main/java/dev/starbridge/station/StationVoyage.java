package dev.starbridge.station;

import dev.starbridge.block.ShipCoreBlockEntity;
import dev.starbridge.compat.galacticraft.CelestialPort;
import dev.starbridge.compat.galacticraft.OriginalStarMap;
import dev.starbridge.compat.rocketry.RocketRouting;
import dev.starbridge.voyage.DriveEconomy;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

/** The end of a station voyage: pay the fare, enter the new orbit and keep the chosen rocket landing site. */
public final class StationVoyage {
    private StationVoyage() {}

    public static void arrive(ServerPlayer pilot, ShipCoreBlockEntity core, String fromKey, String toKey,
                              double costFactor, ServerLevel destination, Vec3 site) {
        var station = StationLink.of(core).orElseThrow(() -> new IllegalStateException("orbit.starbridge.board"));
        var map = OriginalStarMap.ports(pilot.getServer());
        CelestialPort from = map.get(fromKey), target = map.get(toKey);
        if (from == null || target == null || from.key().equals(target.key()) || !destination.dimension().equals(target.dimension()))
            throw new IllegalStateException("orbit.starbridge.landing_route_changed");
        if (core.navigationTier() < target.tier()) throw new IllegalStateException("nav.starbridge.state.technology");
        // Another helm or Advanced Rocketry's warp monitor may have moved the station since this voyage began.
        var here = StationLink.port(pilot.getServer(), station);
        if (here != null && !here.key().equals(target.key())) from = here;
        int fare = DriveEconomy.fare(from.fareTo(target), costFactor);
        var energy = core.getCapability(ForgeCapabilities.ENERGY).resolve()
                .orElseThrow(() -> new IllegalStateException("orbit.starbridge.landing_low_energy"));
        if (energy.extractEnergy(fare, true) != fare) throw new IllegalStateException("orbit.starbridge.landing_low_energy");
        try {
            StationLink.moveTo(station, target);
        } catch (ReflectiveOperationException | LinkageError failure) {
            throw new IllegalStateException("orbit.starbridge.unavailable", failure);
        }
        energy.extractEnergy(fare, false);
        var landing = BlockPos.containing(site);
        int world = CelestialPort.legacyId(target.dimension()).orElseThrow();
        RocketRouting.remember(pilot.getServer(), station.id(), world, landing);
        pilot.sendSystemMessage(Component.translatable("orbit.starbridge.station_arrived", target.title(), landing.getX(), landing.getZ()));
    }
}
