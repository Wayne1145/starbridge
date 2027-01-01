package dev.starbridge.transit;

import dev.starbridge.block.ShipCoreBlockEntity;
import dev.starbridge.compat.vs.VsShipBackend.StorageBounds;
import dev.starbridge.orbit.OrbitModule;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Seats crew who left the game while an earlier version was lifting their ship into its cabin. Removed in 0.4.0. */
public final class SurfaceDeparture {
    private SurfaceDeparture() {}
    private record Deck(UUID core, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> world, Vec3 feet, long until) {}
    private static final Map<UUID,Deck> arrivals=new HashMap<>();
    public static void register() {
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.TickEvent.ServerTickEvent event)->{
            if(event.phase!=net.minecraftforge.event.TickEvent.Phase.END || arrivals.isEmpty())return;
            var server=event.getServer();
            for(var entry:List.copyOf(arrivals.entrySet())) {
                var player=server.getPlayerList().getPlayer(entry.getKey());var deck=entry.getValue();
                if(player==null || player.level().dimension()!=deck.world || server.getTickCount()>deck.until) {arrivals.remove(entry.getKey());continue;}
                var core=dev.starbridge.server.CoreRegistry.find(deck.core).orElse(null);
                if(core==null || OrbitModule.cabinBounds(core).isEmpty()){arrivals.remove(entry.getKey());continue;}
                if(player.getY()<deck.feet.y-3 || player.position().distanceToSqr(deck.feet)>32*32) {
                    player.teleportTo(player.serverLevel(),deck.feet.x,deck.feet.y,deck.feet.z,player.getYRot(),player.getXRot());
                    player.setDeltaMovement(Vec3.ZERO);player.fallDistance=0;
                }
            }
        });
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.server.ServerStoppedEvent event)->arrivals.clear());
    }
    private static final String CREW_RETURN = "starbridge:surface_handoff";
    public static void restoreCrew(ServerPlayer p) {
        var data=p.getPersistentData(); if(!data.contains(CREW_RETURN,Tag.TAG_COMPOUND)) return;
        var tag=data.getCompound(CREW_RETURN);var level=p.serverLevel();
        if(!level.dimension().location().toString().equals(tag.getString("World"))) return;
        var console=BlockPos.of(tag.getLong("Core"));
        if (!(level.getBlockEntity(console) instanceof ShipCoreBlockEntity core)|| !core.id().equals(tag.getUUID("Id"))) return;
        Vec3 feet=new Vec3(tag.getDouble("X"),tag.getDouble("Y"),tag.getDouble("Z"));
        var box=OrbitModule.cabinBounds(core).orElse(null);
        if(box==null)return;
        feet=supportedSeat(level,box,feet);
        p.stopRiding();p.teleportTo(level,feet.x,feet.y,feet.z,p.getYRot(),p.getXRot());p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        arrivals.put(p.getUUID(),new Deck(core.id(),level.dimension(),feet,level.getServer().getTickCount()+120));
        data.remove(CREW_RETURN);
    }
    /** Keep the measured seat when there is headroom. Furnace, wall or stair collisions can need a neighbouring standing spot. */
    private static Vec3 supportedSeat(ServerLevel level,StorageBounds bounds,Vec3 requested) {
        BlockPos foot=BlockPos.containing(requested);
        Vec3 best=null;double bestDistance=Double.POSITIVE_INFINITY;
        for(BlockPos cell:BlockPos.betweenClosed(foot.offset(-3,-2,-3),foot.offset(3,2,3))) {
            var floor=cell.below();
            if (floor.getX()<bounds.minX()||floor.getX()>bounds.maxX()||floor.getY()<bounds.minY()||floor.getY()>bounds.maxY()||floor.getZ()<bounds.minZ()||floor.getZ()>bounds.maxZ()) continue;
            var shape=level.getBlockState(floor).getCollisionShape(level,floor);
            if(shape.isEmpty())continue;
            double x=cell.equals(foot)?requested.x:cell.getX()+.5,z=cell.equals(foot)?requested.z:cell.getZ()+.5;
            double y=floor.getY()+shape.max(net.minecraft.core.Direction.Axis.Y)+.01;
            Vec3 test=new Vec3(x,y,z);double d=test.distanceToSqr(requested);
            if(d<bestDistance && level.noCollision(new AABB(x-.30,y,z-.30,x+.30,y+1.8,z+.30))) {best=test;bestDistance=d;}
        }
        if(best==null)throw new IllegalStateException("No supported standing space in orbital cabin");
        return best;
    }
}
