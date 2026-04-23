package ca.islandhealth.cldscoringv2.model;

import java.util.List;

public record ScoreSummaryV2(
        double scorePercent,
        double effectiveMatched,
        int missing,
        int contradictions,
        int targetGoalElements,
        int pdfRowsDetected,
        int pdfRowsMatched,
        int pdfRowsMissing,
        List<ElementEvidence> elements
) {}
