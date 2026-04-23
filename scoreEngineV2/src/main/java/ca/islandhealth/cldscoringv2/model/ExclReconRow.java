package ca.islandhealth.cldscoringv2.model;

public record ExclReconRow(
        long pkReconResultId,
        String loinc,
        String loincDescr,
        String resultValue,
        String resultType
) {
    public String matchPhrase() {
        if (loincDescr != null && !loincDescr.isBlank()) return loincDescr;
        if (loinc != null && !loinc.isBlank()) return loinc;
        return null;
    }
}
