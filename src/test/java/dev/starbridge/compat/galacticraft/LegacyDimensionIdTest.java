package dev.starbridge.compat.galacticraft;

import org.junit.jupiter.api.Test;

import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LegacyDimensionIdTest {
    @Test
    void readsTheOldDimensionNumber() {
        assertEquals(OptionalInt.of(0), LegacyDimensionId.parse("minecraft:overworld"));
        assertEquals(OptionalInt.of(-28), LegacyDimensionId.parse("retrofit:legacy_dim_-28"));
        assertEquals(OptionalInt.of(-2), LegacyDimensionId.parse("retrofit:legacy_dim_-2"));
        assertEquals(OptionalInt.of(7), LegacyDimensionId.parse("retrofit:legacy_dim_7"));
    }

    @Test
    void otherWorldsHaveNone() {
        assertEquals(OptionalInt.empty(), LegacyDimensionId.parse(null));
        assertEquals(OptionalInt.empty(), LegacyDimensionId.parse("minecraft:the_nether"));
        assertEquals(OptionalInt.empty(), LegacyDimensionId.parse("other:legacy_dim_3"));
        assertEquals(OptionalInt.empty(), LegacyDimensionId.parse("retrofit:legacy_dim_x"));
    }
}
