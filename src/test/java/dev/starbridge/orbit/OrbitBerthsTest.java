package dev.starbridge.orbit;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class OrbitBerthsTest {
    @Test
    void berthsStayFarFromStationsAndInsideTheWorldBorder() {
        for (String origin : new String[] {"home", "moon", "mars", "venus", "europa"}) {
            for (int slot : new int[] {0, 1, 127, 128, OrbitBerths.ROW * OrbitBerths.ROWS - 1}) {
                var c = OrbitBerths.corner(origin, slot, 302, 120, 302, 0, 256);
                assertTrue(c.x() > 3_000_000 && c.z() > 3_000_000, "away from AR stations");
                assertTrue(c.x() + 302 < 29_000_000 && c.z() + 302 < 29_000_000, "inside the border");
            }
        }
    }

    @Test
    void neighbouringSlotsDoNotOverlap() {
        var a = OrbitBerths.corner("home", 0, 302, 40, 302, 0, 256);
        var b = OrbitBerths.corner("home", 1, 302, 40, 302, 0, 256);
        var c = OrbitBerths.corner("home", OrbitBerths.ROW, 302, 40, 302, 0, 256);
        assertTrue(b.x() - a.x() >= 302);
        assertTrue(c.z() - a.z() >= 302);
    }

    @Test
    void departureWorldsGetSeparateRegionsUsually() {
        var regions = new HashSet<Integer>();
        for (String origin : new String[] {"home", "moon", "mars", "venus"}) regions.add(OrbitBerths.region(origin));
        assertEquals(4, regions.size());
        assertEquals(OrbitBerths.region("moon"), OrbitBerths.region("moon"));
    }

    @Test
    void cabinsCentreAroundAHeightEveryWorldCanStore() {
        var low = OrbitBerths.corner("home", 0, 9, 9, 9, 0, 256);
        assertEquals(OrbitBerths.CENTRE_Y - 4, low.y());
        var tall = OrbitBerths.corner("home", 0, 9, 230, 9, 0, 256);
        assertTrue(tall.y() >= 8 && tall.y() + 230 <= 248);
        var overworld = OrbitBerths.corner("home", 0, 9, 9, 9, -64, 320);
        assertEquals(OrbitBerths.CENTRE_Y - 4, overworld.y());
        assertThrows(IllegalArgumentException.class, () -> OrbitBerths.corner("home", 0, 9, 250, 9, 0, 256));
        assertThrows(IllegalArgumentException.class, () -> OrbitBerths.corner("home", 0, 400, 9, 9, 0, 256));
    }

    @Test
    void shiftMovesEntitiesHangingBlocksAndPassengers() {
        var rider = new CompoundTag();
        rider.put("Pos", pos(1, 2, 3));
        var frame = new CompoundTag();
        frame.put("Pos", pos(10.5, 64, -3.5));
        frame.putInt("TileX", 10);
        frame.putInt("TileY", 64);
        frame.putInt("TileZ", -4);
        var passengers = new ListTag();
        passengers.add(rider);
        frame.put("Passengers", passengers);

        OrbitBerths.shift(frame, new BlockPos(100, -10, 1000));

        var moved = frame.getList("Pos", Tag.TAG_DOUBLE);
        assertEquals(110.5, moved.getDouble(0));
        assertEquals(54, moved.getDouble(1));
        assertEquals(996.5, moved.getDouble(2));
        assertEquals(110, frame.getInt("TileX"));
        assertEquals(54, frame.getInt("TileY"));
        assertEquals(996, frame.getInt("TileZ"));
        var carried = frame.getList("Passengers", Tag.TAG_COMPOUND).getCompound(0).getList("Pos", Tag.TAG_DOUBLE);
        assertEquals(101, carried.getDouble(0));
        assertEquals(-8, carried.getDouble(1));
        assertEquals(1003, carried.getDouble(2));
    }

    private static ListTag pos(double x, double y, double z) {
        var list = new ListTag();
        list.add(DoubleTag.valueOf(x));
        list.add(DoubleTag.valueOf(y));
        list.add(DoubleTag.valueOf(z));
        return list;
    }
}
