package fi.frnit.tulenjohtolaskuri.ng;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;

public class ArPlaneSelectionTest {
    @Test public void closerNonVerticalBlocksWallMode() {
        ArPlaneSelection.Decision decision = ArPlaneSelection.choose(true, 0, Arrays.asList(
                new ArPlaneSelection.Candidate(true, false, true, false),
                new ArPlaneSelection.Candidate(true, false, true, true)));
        assertEquals(ArPlaneSelection.Result.CLOSER_NON_VERTICAL, decision.result);
    }

    @Test public void allModeAcceptsClosestValidPlane() {
        ArPlaneSelection.Decision decision = ArPlaneSelection.choose(false, 0, Arrays.asList(
                new ArPlaneSelection.Candidate(true, false, true, false)));
        assertEquals(ArPlaneSelection.Result.ACCEPTED, decision.result);
        assertEquals(0, decision.candidateIndex);
    }

    @Test public void invalidPlanesAreIgnoredAndVerticalIsAccepted() {
        ArPlaneSelection.Decision decision = ArPlaneSelection.choose(true, 1, Arrays.asList(
                new ArPlaneSelection.Candidate(false, false, true, true),
                new ArPlaneSelection.Candidate(true, true, true, true),
                new ArPlaneSelection.Candidate(true, false, false, true),
                new ArPlaneSelection.Candidate(true, false, true, true)));
        assertEquals(ArPlaneSelection.Result.ACCEPTED, decision.result);
        assertEquals(3, decision.candidateIndex);
    }

    @Test public void wallModeExplainsMissingVerticalMapping() {
        ArPlaneSelection.Decision decision = ArPlaneSelection.choose(true, 0, Collections.singletonList(
                new ArPlaneSelection.Candidate(true, false, false, false)));
        assertEquals(ArPlaneSelection.Result.NO_VERTICAL_MAPPED, decision.result);
    }
}
