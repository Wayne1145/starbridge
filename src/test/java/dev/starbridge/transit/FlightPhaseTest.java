package dev.starbridge.transit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FlightPhaseTest {
    private static FlightPhase phase(boolean orbit, boolean inSpace, boolean landing,
                                     boolean descending, boolean transfer) {
        return FlightPhase.of(new FlightPhase.Signals(false, orbit, inSpace, landing, descending, transfer));
    }

    @Test
    void aStationIsParkedOrInTransit() {
        assertEquals(FlightPhase.IN_ORBIT, FlightPhase.of(new FlightPhase.Signals(true, false, true, false, false, false)));
        assertEquals(FlightPhase.STATION_TRANSIT, FlightPhase.of(new FlightPhase.Signals(true, true, true, true, false, false)));
    }

    @Test
    void eachStageOnItsOwn() {
        assertEquals(FlightPhase.DOCKED, phase(false, false, false, false, false));
        assertEquals(FlightPhase.ORBIT, phase(true, false, false, false, false));
        assertEquals(FlightPhase.SPACE, phase(true, true, false, false, false));
        assertEquals(FlightPhase.LANDING_SURVEY, phase(true, true, true, false, false));
        assertEquals(FlightPhase.DESCENDING, phase(false, false, false, true, false));
        assertEquals(FlightPhase.TRANSFER, phase(false, false, false, false, true));
    }

    @Test
    void laterStagesWinWhileEarlierStateIsStillHeld() {
        assertEquals(FlightPhase.DESCENDING, phase(true, true, true, true, false), "the orbit leg ends on landing");
        assertEquals(FlightPhase.TRANSFER, phase(true, false, false, true, true));
    }

    @Test
    void spaceAndSurveyOnlyCountDuringOrbit() {
        assertEquals(FlightPhase.DOCKED, phase(false, true, true, false, false));
    }
}
