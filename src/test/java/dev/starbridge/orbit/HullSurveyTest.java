package dev.starbridge.orbit;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HullSurveyTest {
    private static List<OrbitWire.Voxel> solid(int n, int stride) {
        var cells = new ArrayList<OrbitWire.Voxel>();
        for (int x = 0; x < n; x++) for (int y = 0; y < n; y++) for (int z = 0; z < n; z++)
            cells.add(new OrbitWire.Voxel(x * stride, y * stride, z * stride, stride, stride, stride, 1));
        return cells;
    }

    @Test
    void buriedCellsAreDroppedAndTheShellIsKept() {
        var shell = HullSurvey.surface(solid(3, 2), 2);
        assertEquals(26, shell.size(), "only the centre of a 3×3×3 block is hidden");
        assertTrue(shell.stream().noneMatch(v -> v.x() == 2 && v.y() == 2 && v.z() == 2));
        assertEquals(98, HullSurvey.surface(solid(5, 1), 1).size(), "5³ minus the 3³ core");
    }

    @Test
    void hollowCabinsKeepTheirWalls() {
        var cells = new ArrayList<OrbitWire.Voxel>(solid(4, 1));
        cells.removeIf(v -> v.x() == 1 && v.y() == 1 && v.z() == 1);
        // 63 cells remain; the three cells touching the pocket stay, the other four core cells are still buried.
        var shell = HullSurvey.surface(cells, 1);
        assertEquals(59, shell.size());
        assertTrue(shell.stream().anyMatch(v -> v.x() == 2 && v.y() == 1 && v.z() == 1), "a cell next to an air pocket stays visible");
    }

    @Test
    void longCabinsSampleEverySecondBlock() {
        assertEquals(2, HullSurvey.stride(19, 8, 300));
        assertEquals(1, HullSurvey.stride(20, 12, 40));
        int step = HullSurvey.stride(320, 320, 320);
        assertTrue((long) ceil(320, step) * ceil(320, step) * ceil(320, step) <= HullSurvey.MAX_SAMPLES);
    }

    @Test
    void theLargestSurveyFitsInOnePacket() {
        long worst = 16 + 6 + 5 + (long) HullSurvey.MAX_SAMPLES * HullSurvey.VOXEL_BYTES;
        assertTrue(worst < 256 * 1024, "worst hull packet " + worst + " bytes");
    }

    private static int ceil(int n, int d) {
        return (n + d - 1) / d;
    }
}
