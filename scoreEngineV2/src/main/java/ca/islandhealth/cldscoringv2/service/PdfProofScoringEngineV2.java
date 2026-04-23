package ca.islandhealth.cldscoringv2.service;

import ca.islandhealth.cldscoringv2.config.V2ScoringProperties;
import ca.islandhealth.cldscoringv2.model.ElementEvidence;
import ca.islandhealth.cldscoringv2.model.ExclReconRow;
import ca.islandhealth.cldscoringv2.model.PdfObservedRow;
import ca.islandhealth.cldscoringv2.model.ScoreSummaryV2;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class PdfProofScoringEngineV2 {

    private final V2ScoringProperties props;

    public PdfProofScoringEngineV2(V2ScoringProperties props) {
        this.props = props;
    }

    // Extract the first numeric token from a string (ignores units/ranges/flags)
    private static final Pattern FIRST_NUM = Pattern.compile("^(-?\\d+(?:\\.\\d+)?)$");

    // Recognize footnote/flag tokens like *1, f1, f2, etc.
    private static final Pattern FOOTNOTE = Pattern.compile("^(\\*\\d+|f\\d+)$", Pattern.CASE_INSENSITIVE);

    // Rows we never want to treat as analyte “proof rows”
    private static final Set<String> STRUCTURAL_LABELS = Set.of(
            "date collected",
            "time collected",
            "procedure",
            "units",
            "ref interval",
            "print date/time",
            "report copies to"
    );

    // Narrative/reference content that should not be interpreted as analyte results
    private static boolean isNarrativeLine(String raw) {
        if (raw == null) return true;
        String t = raw.trim().toLowerCase(Locale.ROOT);
        if (t.isBlank()) return true;

        // These appear in reference blocks (stages, trimester ranges, expected values)
        if (t.contains("expected values")) return true;
        if (t.contains("trimester")) return true;
        if (t.contains("postmenopausal")) return true;
        if (t.contains("follicular")) return true;
        if (t.contains("midcycle")) return true;
        if (t.contains("luteal")) return true;
        if (t.contains("stage ")) return true;
        if (t.contains("female:")) return true;
        if (t.contains("male:")) return true;

        // Colon lines are very often narrative ("Female:", "Male:", "*1:", "f2:", etc.)
        if (t.contains(":")) {
            return true;
        }
        return false;
    }

    // Some obvious non-result lines to skip early
    private static boolean isNoiseLine(String raw) {
        if (raw == null) return true;
        String t = raw.trim().toLowerCase(Locale.ROOT);
        if (t.isBlank()) return true;
        return t.startsWith("page ")
                || t.contains("rrid:")
                || t.contains("patient inquiries")
                || t.contains("patient phone")
                || t.contains("enc#")
                || t.contains("department of laboratory medicine");
    }

    private static String norm(String s) {
        if (s == null) return "";
        String t = s.replace('\u00A0', ' ').trim();
        t = t.replaceAll("\\s+", " ");
        return t.toLowerCase(Locale.ROOT);
    }

    private static boolean isStructuralLabel(String label) {
        String ln = norm(label);
        for (String s : STRUCTURAL_LABELS) {
            if (ln.equals(s) || ln.startsWith(s)) return true;
        }
        return false;
    }

    private static String normalizeHtml(String s) {
        if (s == null) return null;
        // Defensive: keep comparisons stable when PDF text includes < or >
        return s.replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String normalizeNumericToken(String s) {
        if (s == null) return null;
        String t = normalizeHtml(s).trim();
        t = t.replace("<=", "").replace(">=", "");
        t = t.replace("<", "").replace(">", "");
        Matcher m = FIRST_NUM.matcher(t);
        return m.matches() ? m.group(1) : null;
    }

    private static boolean isTimeLike(String token) {
        if (token == null) return false;
        String t = token.trim();
        return t.matches("^\\d{1,2}:\\d{2}$");
    }

    private static boolean isDateLike(String token) {
        if (token == null) return false;
        String t = token.trim();
        return t.matches("^\\d{1,2}-[A-Za-z]{3}-\\d{4}$");
    }

    private static boolean isValueKeywordStart(String token) {
        if (token == null) return false;
        String t = token.trim().toLowerCase(Locale.ROOT);
        return t.equals("see")
                || t.equals("negative")
                || t.equals("positive")
                || t.equals("not")
                || t.equals("detected")
                || t.equals("present")
                || t.equals("normal")
                || t.equals("fasting");
    }

    private static String tryReadKeywordValue(List<String> tokens, int idx) {
        String t = tokens.get(idx).toLowerCase(Locale.ROOT);
        if (t.equals("see") && idx + 1 < tokens.size() && tokens.get(idx + 1).equalsIgnoreCase("comment")) {
            return "See Comment";
        }
        if (t.equals("not") && idx + 1 < tokens.size() && tokens.get(idx + 1).equalsIgnoreCase("detected")) {
            return "Not Detected";
        }
        if (t.equals("detected")) return "Detected";
        if (t.equals("negative")) return "Negative";
        if (t.equals("positive")) return "Positive";
        if (t.equals("present")) return "Present";
        if (t.equals("normal")) return "Normal";
        if (t.equals("fasting")) return "Fasting";
        return null;
    }

    private static int keywordTokenSpan(String keywordValue) {
        if (keywordValue == null) return 1;
        if (keywordValue.equalsIgnoreCase("See Comment")) return 2;
        if (keywordValue.equalsIgnoreCase("Not Detected")) return 2;
        return 1;
    }

    /**
     * Extract candidate proof rows from the PDF.
     *
     * IMPORTANT: We choose the FIRST VALUE TOKEN (numeric or keyword) and
     * ignore trailing unit/range columns.
     */
    private List<PdfObservedRow> extractPdfRows(List<String> pdfLines) {
        List<PdfObservedRow> out = new ArrayList<>();


        for (int i = 0; i < pdfLines.size(); i++) {
            String raw = pdfLines.get(i);
            if (isNoiseLine(raw)) continue;

            String line = raw == null ? "" : raw.replace('\u00A0', ' ').trim();
            if (line.isBlank()) continue;

            // Skip narrative/reference-heavy lines that inflate detection counts
            if (isNarrativeLine(line)) continue;

            // Skip footnote paragraphs like "*1: ..."
            if (line.startsWith("*") && line.contains(":")) continue;

            List<String> tokens = Arrays.asList(line.split("\\s+"));
            if (tokens.size() < 2) continue;

            int valueIdx = -1;
            String value = null;

            // Find first plausible value token
            for (int t = 0; t < tokens.size(); t++) {
                String tok = normalizeHtml(tokens.get(t));
                if (tok == null || tok.isBlank()) continue;
                if (isTimeLike(tok) || isDateLike(tok)) continue;
                // Skip alphanumeric tokens like "A1c" that contain digits but are not numeric values
                if (tok.matches(".*[A-Za-z].*") && tok.matches(".*\\d.*")) continue;

                if (isValueKeywordStart(tok)) {
                    String kv = tryReadKeywordValue(tokens, t);
                    if (kv != null) {
                        valueIdx = t;
                        value = kv;
                        break;
                    }
                }

                if (normalizeNumericToken(tok) != null) {
                    valueIdx = t;
                    value = tok;
                    break;
                }
            }

            if (valueIdx <= 0 || value == null) continue;

            // Label is everything before the value token
            String label = String.join(" ", tokens.subList(0, valueIdx)).trim();
            if (label.isBlank()) continue;

            // Exclude structural rows
            if (isStructuralLabel(label)) continue;

            // Optional unit: first token after value that isn't a footnote and isn't ref-range
            int span = keywordTokenSpan(value);
            int unitIdx = valueIdx + span;
            String unit = null;
            while (unitIdx < tokens.size()) {
                String u = tokens.get(unitIdx);
                if (u == null) {
                    unitIdx++;
                    continue;
                }
                if (FOOTNOTE.matcher(u).matches()) {
                    unitIdx++;
                    continue;
                }
                if (u.matches("^\\d+(?:\\.\\d+)?-\\d+(?:\\.\\d+)?$")) break; // ref range start
                unit = u;
                break;
            }

            out.add(new PdfObservedRow(label, value, unit, i, raw));
        }
        return out;
    }

    private static class MatchResult {
        ExclReconRow row;
        String outcome;
        double weight;
        String basis;

        MatchResult(ExclReconRow row, String outcome, double weight, String basis) {
            this.row = row;
            this.outcome = outcome;
            this.weight = weight;
            this.basis = basis;
        }
    }

    private static int labelStrength(String pdfLabelNorm, String exclDescrNorm) {
        if (pdfLabelNorm.isBlank() || exclDescrNorm.isBlank()) return 0;
        if (pdfLabelNorm.equals(exclDescrNorm)) return 2; // exact
        if (pdfLabelNorm.contains(exclDescrNorm) || exclDescrNorm.contains(pdfLabelNorm)) return 1; // contains
        return 0;
    }

    private static boolean textValueEquals(String a, String b) {
        if (a == null || b == null) return false;
        String an = norm(normalizeHtml(a));
        String bn = norm(normalizeHtml(b));
        return !an.isBlank() && an.equals(bn);
    }

    /**
     * FULLY CORRECTED matcher:
     *  - Identity dominance: if any candidate has labelStrength==2, only those candidates compete.
     *  - Option A: CONTRADICTION only allowed when labelStrength==2.
     */
    private MatchResult matchPdfRowToRecon(PdfObservedRow pr, List<ExclReconRow> reconRows) {

        String pdfLabelN = norm(pr.label());
        String pdfValRaw = pr.value();
        String pdfNum = normalizeNumericToken(pdfValRaw);

        // Phase 1: find maximum labelStrength present (dominance gate)
        int maxLabelStrength = 0;
        for (ExclReconRow r : reconRows) {
            String descr = r.matchPhrase();
            if (descr == null || descr.isBlank()) continue;
            int ls = labelStrength(pdfLabelN, norm(descr));
            if (ls > maxLabelStrength) maxLabelStrength = ls;
        }

        if (maxLabelStrength == 0) {
            return new MatchResult(null, "MISSING", 0.0, "PDF_ROW_NO_EXCL_MATCH");
        }

        // Phase 2: choose best candidate ONLY among those at maxLabelStrength
        ExclReconRow best = null;
        int bestScore = -1;
        int bestLabelStrength = 0;
        boolean bestTextEqual = false;

        for (ExclReconRow r : reconRows) {
            String descr = r.matchPhrase();
            if (descr == null || descr.isBlank()) continue;

            String descrN = norm(descr);
            int ls = labelStrength(pdfLabelN, descrN);
            if (ls < maxLabelStrength) continue; // dominance filter

            String exclNum = normalizeNumericToken(r.resultValue());
            boolean numericEqual = (pdfNum != null && exclNum != null && pdfNum.equals(exclNum));
            boolean textEqual = textValueEquals(pdfValRaw, r.resultValue());

            int score = ls * 100;
            if (numericEqual) score += 20;
            else if (textEqual) score += 10;

            if (score > bestScore) {
                bestScore = score;
                best = r;
                bestLabelStrength = ls;
                bestTextEqual = textEqual;
            }
        }

        if (best == null) {
            return new MatchResult(null, "MISSING", 0.0, "PDF_ROW_NO_EXCL_MATCH");
        }

        // Numeric-first with Option A: contradiction only when identity is exact (labelStrength==2)
        String exclNumBest = normalizeNumericToken(best.resultValue());
        if (pdfNum != null && exclNumBest != null) {

            if (pdfNum.equals(exclNumBest)) {
                return new MatchResult(best, "MATCHED_STRONG", 1.0, "PDF_LABEL+NUMERIC_VALUE");
            }

            if (bestLabelStrength == 2) {
                return new MatchResult(best, "CONTRADICTION", 0.0, "PDF_NUMERIC_VALUE_MISMATCH");
            }

            return new MatchResult(best, "MATCHED_PARTIAL", 0.5, "PDF_LABEL_NON_EXACT_NUMERIC_IGNORED");
        }

        // Non-numeric: if text equal => strong
        if (bestTextEqual) {
            return new MatchResult(best, "MATCHED_STRONG", 1.0, "PDF_LABEL+VALUE_TEXT");
        }

        // Exact identity but value not comparable => partial
        if (bestLabelStrength == 2) {
            return new MatchResult(best, "MATCHED_PARTIAL", 0.5, "PDF_LABEL_ONLY");
        }

        // Non-exact identity => partial, explicitly non-contradicting
        return new MatchResult(best, "MATCHED_PARTIAL", 0.5, "PDF_LABEL_NON_EXACT_MATCH");
    }

    private static String clip(String s, int max) {
        if (s == null) return null;
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max) + "...";
    }

    /**
     * PDF-first proof scoring:
     * - Parse candidate result rows from the PDF (proof claims).
     * - For each PDF row, verify it exists in EXCL_Recon for that accession.
     * - missing = PDF rows missing in EXCL (not EXCL rows missing in PDF).
     */
    public ScoreSummaryV2 scorePdfProof(List<String> pdfLines, List<ExclReconRow> reconRows, Integer targetGoalOverride) {

        int targetGoal = (targetGoalOverride != null && targetGoalOverride > 0)
                ? targetGoalOverride
                : props.getTargetGoalElements();

        List<PdfObservedRow> pdfRows = extractPdfRows(pdfLines);
        int pdfRowsDetected = pdfRows.size();

        List<ElementEvidence> evidence = new ArrayList<>();
        double effectiveMatched = 0.0;
        int pdfRowsMatched = 0;
        int pdfRowsMissing = 0;
        int contradictions = 0;

        for (PdfObservedRow pr : pdfRows) {
            MatchResult mr = matchPdfRowToRecon(pr, reconRows);

            if ("MISSING".equals(mr.outcome)) {
                pdfRowsMissing++;
                evidence.add(new ElementEvidence(
                        0L,
                        null,
                        pr.label(),
                        pr.value(),
                        "PDF",
                        "MISSING",
                        0.0,
                        mr.basis,
                        pr.pdfLineIndex(),
                        clip(pr.pdfLineExcerpt(), 220)
                ));
                continue;
            }

            if ("CONTRADICTION".equals(mr.outcome)) {
                contradictions++;
                evidence.add(new ElementEvidence(
                        mr.row.pkReconResultId(),
                        mr.row.loinc(),
                        mr.row.loincDescr(),
                        mr.row.resultValue(),
                        mr.row.resultType(),
                        "CONTRADICTION",
                        0.0,
                        mr.basis,
                        pr.pdfLineIndex(),
                        clip(pr.pdfLineExcerpt(), 220)
                ));
                continue;
            }

            pdfRowsMatched++;
            effectiveMatched += mr.weight;
            evidence.add(new ElementEvidence(
                    mr.row.pkReconResultId(),
                    mr.row.loinc(),
                    mr.row.loincDescr(),
                    mr.row.resultValue(),
                    mr.row.resultType(),
                    mr.outcome,
                    mr.weight,
                    mr.basis,
                    pr.pdfLineIndex(),
                    clip(pr.pdfLineExcerpt(), 220)
            ));
        }

        int missing = pdfRowsMissing;
        double scorePercent = targetGoal <= 0 ? 0.0 : (effectiveMatched / targetGoal) * 100.0;

        return new ScoreSummaryV2(
                scorePercent,
                effectiveMatched,
                missing,
                contradictions,
                targetGoal,
                pdfRowsDetected,
                pdfRowsMatched,
                pdfRowsMissing,
                evidence
        );
    }
}