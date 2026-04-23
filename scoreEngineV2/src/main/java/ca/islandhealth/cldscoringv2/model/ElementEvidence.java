package ca.islandhealth.cldscoringv2.model;

public record ElementEvidence(
        long pkReconResultId,
        String loinc,
        String loincDescr,
        String resultValue,
        String resultType,
        String outcome,
        double weight,
        String basis,
        Integer pdfLineIndex,
        String pdfLineExcerpt
) {}
