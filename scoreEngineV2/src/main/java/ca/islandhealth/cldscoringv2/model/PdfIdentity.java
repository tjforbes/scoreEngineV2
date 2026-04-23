package ca.islandhealth.cldscoringv2.model;

public record PdfIdentity(
        String accession,
        String mrn,
        String phn
) {
    public boolean hasPatientIdentity() {
        return (mrn != null && !mrn.isBlank()) || (phn != null && !phn.isBlank());
    }
}
