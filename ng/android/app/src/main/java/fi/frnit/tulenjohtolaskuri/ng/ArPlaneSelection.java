package fi.frnit.tulenjohtolaskuri.ng;

import java.util.List;

/** Pure hit ordering rules for the local indoor name-tag demo. */
public final class ArPlaneSelection {
    public enum Result { ACCEPTED, CLOSER_NON_VERTICAL, NO_VERTICAL_MAPPED, OUTSIDE_POLYGON, NO_SURFACE }

    public static final class Candidate {
        public final boolean tracked;
        public final boolean subsumed;
        public final boolean insidePolygon;
        public final boolean vertical;

        public Candidate(boolean tracked, boolean subsumed, boolean insidePolygon, boolean vertical) {
            this.tracked = tracked;
            this.subsumed = subsumed;
            this.insidePolygon = insidePolygon;
            this.vertical = vertical;
        }
    }

    public static final class Decision {
        public final Result result;
        public final int candidateIndex;

        private Decision(Result result, int candidateIndex) {
            this.result = result;
            this.candidateIndex = candidateIndex;
        }
    }

    private ArPlaneSelection() { }

    /** Candidates must be in ARCore hit-test order, nearest first. */
    public static Decision choose(boolean wallMode, int mappedVerticalCount, List<Candidate> candidates) {
        boolean trackedPlane = false;
        boolean outsidePolygon = false;
        for (int i = 0; i < candidates.size(); i++) {
            Candidate candidate = candidates.get(i);
            if (!candidate.tracked || candidate.subsumed) continue;
            trackedPlane = true;
            if (!candidate.insidePolygon) {
                outsidePolygon = true;
                continue;
            }
            if (wallMode && !candidate.vertical) {
                return new Decision(Result.CLOSER_NON_VERTICAL, -1);
            }
            return new Decision(Result.ACCEPTED, i);
        }
        if (wallMode && mappedVerticalCount == 0) {
            return new Decision(Result.NO_VERTICAL_MAPPED, -1);
        }
        if (trackedPlane && outsidePolygon) {
            return new Decision(Result.OUTSIDE_POLYGON, -1);
        }
        return new Decision(Result.NO_SURFACE, -1);
    }
}
