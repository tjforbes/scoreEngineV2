package ca.islandhealth.cldscoringv2.service;

import java.util.Locale;
import java.util.regex.Pattern;

public final class PdfTextNormalizer {
    private PdfTextNormalizer() {}
    private static final Pattern MULTISPACE = Pattern.compile("\s+");

    public static String norm(String s) {
        if (s == null) return "";
        String t = s;
        t = t.replace("\u00A0", " ");
        t = t.replace("\t", " ");
        t = t.replaceAll("\\.\\s+", ".");
        t = MULTISPACE.matcher(t.trim()).replaceAll(" ");
        return t.toLowerCase(Locale.ROOT);
    }
}
