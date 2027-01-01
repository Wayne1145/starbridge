package dev.starbridge.legacydock;

import io.netty.buffer.ByteBuf;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Kept free of game class references so the two Forge runtimes remain isolated. */
public final class DockBridge {
    public static final int MAX_LENGTH=300, MAX_HEIGHT=64, MAX_VOLUME=2025000;
    private DockBridge() {}
    private static volatile Field monitor;
    private static volatile Method blockAt;
    private static volatile Method canBreath;
    private static final Map<Integer,Object> shown=new ConcurrentHashMap<>();
    public static int scanLimit(Object world, int x, int y, int z) {
        if (world == null) return 16;
        try {
            if (blockAt==null) {
                ClassLoader loader=world.getClass().getClassLoader();
                Class<?> worldType=Class.forName("net.minecraft.world.World",false,loader);
                Method lookup;
                try { lookup=worldType.getMethod("func_147439_a",int.class,int.class,int.class); }
                catch (NoSuchMethodException development) { lookup=worldType.getMethod("getBlock",int.class,int.class,int.class); }
                monitor=Class.forName("zmaster587.advancedRocketry.api.AdvancedRocketryBlocks",false,loader).getField("blockMonitoringStation");
                blockAt=lookup;
            }
            Object upgrade=monitor.get(null);
            return upgrade!=null && blockAt.invoke(world,x,y+1,z)==upgrade ? MAX_LENGTH : 16;
        } catch (ReflectiveOperationException e) { throw new IllegalStateException("Cannot inspect the Advanced Rocketry monitoring station",e); }
    }
    /** A world is in its own system. Advanced Rocketry denies that for worlds it does not list, so no rocket could leave them. */
    public static boolean sameSystem(Object worlds,int target,int from) {
        if(target==from) return true;
        try {
            return (Boolean)worlds.getClass().getMethod("areDimensionsInSamePlanetMoonSystem",int.class,int.class).invoke(worlds,target,from);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException("Cannot compare Advanced Rocketry worlds",e); }
    }
    /** The world a station or moon circles, as it should look from there. */
    public static Object orbited(Object body) {
        try {
            int world=(Integer)body.getClass().getMethod("getParentPlanet").invoke(body);
            if(world==-1) return null;
            Class<?> worlds=Class.forName("zmaster587.advancedRocketry.dimension.DimensionManager",false,body.getClass().getClassLoader());
            return shown(worlds.getMethod("getInstance").invoke(null),world);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException("Cannot read an Advanced Rocketry orbit",e); }
    }
    /**
     * Advanced Rocketry's entry for a world. It answers the Earth for worlds it does not list; those that Galacticraft
     * knows get an entry of their own, with Galacticraft's name for them.
     */
    public static Object shown(Object worlds,int world) {
        try {
            Object listed=worlds.getClass().getMethod("getDimensionProperties",int.class).invoke(worlds,world);
            if(world==0||world==Integer.MIN_VALUE||(Boolean)worlds.getClass().getMethod("isDimensionCreated",int.class).invoke(worlds,world)) return listed;
            Object known=shown.get(world);
            if(known!=null) return known;
            ClassLoader loader=worlds.getClass().getClassLoader();
            Class<?> registry;
            try { registry=Class.forName("micdoodle8.mods.galacticraft.api.galaxies.GalaxyRegistry",true,loader); }
            catch (ClassNotFoundException alone) { return listed; }
            Object body=registry.getMethod("getCelestialBodyFromDimensionID",int.class).invoke(null,world);
            if(body==null) return listed;
            Object entry=listed.getClass().getConstructor(int.class).newInstance(world);
            entry.getClass().getMethod("setName",String.class).invoke(entry,body.getClass().getMethod("getLocalizedName").invoke(body));
            entry.getClass().getField("customIcon").set(entry,look((String)body.getClass().getMethod("getName").invoke(body)));
            entry.getClass().getMethod("setAtmosphereDensityDirect",int.class).invoke(entry,0);
            shown.put(world,entry);
            return entry;
        } catch (ReflectiveOperationException e) { throw new IllegalStateException("Cannot describe world "+world,e); }
    }
    /** The closest of Advanced Rocketry's own planet pictures. Most other worlds are bare rock, like the Moon. */
    static String look(String body) {
        switch(body.toLowerCase(Locale.ROOT).replaceFirst("ep$","")) { // ExtraPlanets calls its second Jupiter JupiterEP.
            case "mars": return "MARSLIKE";
            case "venus": case "io": return "VENUSIAN";
            case "jupiter": case "saturn": return "GASGIANTBROWN";
            case "uranus": case "neptune": return "GASGIANTBLUE";
            case "titan": return "DESERT";
            case "europa": case "enceladus": case "triton": case "pluto": return "ICEWORLD";
            default: return "MOON";
        }
    }
    /** Galacticraft marks its monsters, and those of its add-ons, as needing no air. Advanced Rocketry only looks at their armor. */
    public static boolean needsNoAir(boolean protectedByArmor,Object being) {
        if(protectedByArmor) return true;
        try {
            if(canBreath==null) canBreath=Class.forName("micdoodle8.mods.galacticraft.api.entity.IEntityBreathable",false,
                being.getClass().getClassLoader()).getMethod("canBreath");
            return canBreath.getDeclaringClass().isInstance(being)&&(Boolean)canBreath.invoke(being);
        } catch (ClassNotFoundException alone) { return false; }
        catch (ReflectiveOperationException e) { throw new IllegalStateException("Cannot ask whether a creature needs air",e); }
    }
    /** Original packets for small rockets retain the one-byte layout. Each longer axis uses an extension marker. */
    public static ByteBuf writeAxis(ByteBuf out,int length) {
        if(length<1||length>MAX_LENGTH) throw new IllegalArgumentException("Invalid rocket dimension");
        return length<=127 ? out.writeByte(length) : out.writeByte(0).writeShort(length);
    }
    public static int readAxis(ByteBuf in) {
        int value=in.readUnsignedByte();
        if(value==0) value=in.readUnsignedShort();
        if(value<1||value>MAX_LENGTH) throw new IllegalArgumentException("Invalid rocket dimension");
        return value;
    }
    public static void checkSize(int x,int y,int z) {
        if(x<1||x>MAX_LENGTH||y<1||y>MAX_HEIGHT||z<1||z>MAX_LENGTH||(long)x*y*z>MAX_VOLUME)
            throw new IllegalArgumentException("Rocket exceeds the orbital dock's working volume");
    }
}
