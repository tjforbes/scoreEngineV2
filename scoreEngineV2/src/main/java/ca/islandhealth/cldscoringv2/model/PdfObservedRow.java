package ca.islandhealth.cldscoringv2.model;

public record PdfObservedRow(
        String label,
        String value,
        String unit,
        int pdfLineIndex,
        String pdfLineExcerpt
) {}
