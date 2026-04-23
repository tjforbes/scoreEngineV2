package ca.islandhealth.cldscoringv2.service;

import ca.islandhealth.cldscoringv2.config.V2ScoringProperties;
import ca.islandhealth.cldscoringv2.model.ExclReconRow;
import ca.islandhealth.cldscoringv2.model.ScoreSummaryV2;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ScoringServiceV2
 *
 * Responsibilities:
 *  - Orchestrates PDF-first scoring
 *  - Fetches EXCL_Recon rows for an accession
 *  - Canonicalizes EXCL rows using chrtDistTrackingProto.dbo.loinc_codes
 *    (EXCL loinc_descr is ignored for matching purposes)
 *  - Invokes PdfProofScoringEngineV2
 *  - Persists results via ScoreResultWriterV2
 */
@Service
public class ScoringServiceV2 {

    private final PdfTextExtractorV2 extractor;
    private final ExclReconDao exclDao;
    private final LoincNarrativeDao loincNarrativeDao;
    private final PdfProofScoringEngineV2 scorer;
    private final ScoreResultWriterV2 writer;
    private final V2ScoringProperties props;

    public ScoringServiceV2(
            PdfTextExtractorV2 extractor,
            ExclReconDao exclDao,
            LoincNarrativeDao loincNarrativeDao,
            PdfProofScoringEngineV2 scorer,
            ScoreResultWriterV2 writer,
            V2ScoringProperties props
    ) {
        this.extractor = extractor;
        this.exclDao = exclDao;
        this.loincNarrativeDao = loincNarrativeDao;
        this.scorer = scorer;
        this.writer = writer;
        this.props = props;
    }

    public Map<String, Object> score(String fileName, Integer targetGoalOverride) throws Exception {

        // ------------------------------------------------------------
        // 1) Extract PDF text + identity
        // ------------------------------------------------------------
        PdfTextExtractorV2.Result pdf = extractor.extract(fileName);

        // ------------------------------------------------------------
        // 2) Identity gate (Phase‑1 safety rule)
        // ------------------------------------------------------------
        if (props.isRequirePatientIdentity() && !pdf.identity().hasPatientIdentity()) {

            Map<String, Object> raw = Map.of(
                    "engine", "CLDScoringV2",
                    "requestId", pdf.requestId(),
                    "identity", Map.of(
                            "accession", pdf.identity().accession(),
                            "mrn", pdf.identity().mrn(),
                            "phn", pdf.identity().phn()
                    ),
                    "reason", "Missing patient identity (MRN/PHN) in PDF text",
                    "config", Map.of("requirePatientIdentity", true)
            );

            writer.upsert(
                    pdf.requestId(),
                    pdf.identity().accession(),
                    0L,
                    "CLD_SCORING_V2",
                    "FAIL",
                    0.0,
                    "Identity gate failed: MRN/PHN not found in PDF text",
                    0.0,
                    0,
                    0,
                    0,
                    0,
                    0,
                    raw
            );

            return Map.of(
                    "status", "fail",
                    "requestId", pdf.requestId(),
                    "accession", pdf.identity().accession(),
                    "mrn", pdf.identity().mrn(),
                    "phn", pdf.identity().phn(),
                    "scorePercent", 0.0,
                    "reason", "Missing patient identity (MRN/PHN)"
            );
        }

        // ------------------------------------------------------------
        // 3) Fetch EXCL_Recon rows (delivery truth)
        // ------------------------------------------------------------
        List<ExclReconRow> recon =
                exclDao.fetchByAccession(pdf.identity().accession());

        // ------------------------------------------------------------
        // 4) Canonicalize EXCL rows by LOINC
        //
        // IMPORTANT:
        //  - EXCL_Recon.loinc_descr is NOT trusted for matching
        //  - Canonical narrative is resolved exclusively from loinc_codes
        // ------------------------------------------------------------
        List<ExclReconRow> reconCanonical = recon.stream()
                .map(r -> {
                    String canonical =
                            loincNarrativeDao.resolveNarrative(r.loinc());

                    if (canonical != null && !canonical.isBlank()) {
                        return new ExclReconRow(
                                r.pkReconResultId(),
                                r.loinc(),
                                canonical,          // authoritative narrative
                                r.resultValue(),
                                r.resultType()
                        );
                    }

                    // Fallback only if loinc_codes truly has no entry
                    return r;
                })
                .toList();

        // ------------------------------------------------------------
        // 5) Score (PDF-first proof, EXCL verifies)
        // ------------------------------------------------------------
        ScoreSummaryV2 summary =
                scorer.scorePdfProof(
                        pdf.lines(),
                        reconCanonical,
                        targetGoalOverride
                );

        // ------------------------------------------------------------
        // 6) Build raw evidence payload (audit/debug)
        // ------------------------------------------------------------
        Map<String, Object> raw = new HashMap<>();
        raw.put("engine", "CLDScoringV2");
        raw.put("requestId", pdf.requestId());
        raw.put("identity", Map.of(
                "accession", pdf.identity().accession(),
                "mrn", pdf.identity().mrn(),
                "phn", pdf.identity().phn()
        ));
        raw.put("config", Map.of(
                "targetGoalElements", summary.targetGoalElements(),
                "requirePatientIdentity", props.isRequirePatientIdentity()
        ));
        raw.put("pdfProof", Map.of(
                "pdfRowsDetected", summary.pdfRowsDetected(),
                "pdfRowsMatched", summary.pdfRowsMatched(),
                "pdfRowsMissing", summary.pdfRowsMissing()
        ));
        raw.put("results", Map.of(
                "scorePercent", summary.scorePercent(),
                "effectiveMatched", summary.effectiveMatched(),
                "missing", summary.missing(),
                "contradictions", summary.contradictions()
        ));
        raw.put("elements", summary.elements());

        // ------------------------------------------------------------
        // 7) Persist score result
        // ------------------------------------------------------------
        String notes =
                "V2 PDF-first proof; " +
                        "goalElements=" + summary.targetGoalElements() +
                        "; effectiveMatched=" + summary.effectiveMatched() +
                        "; scorePercent=" + summary.scorePercent() +
                        "; pdfRowsDetected=" + summary.pdfRowsDetected() +
                        "; pdfRowsMatched=" + summary.pdfRowsMatched() +
                        "; pdfRowsMissing=" + summary.pdfRowsMissing();

        writer.upsert(
                pdf.requestId(),
                pdf.identity().accession(),
                0L,
                "CLD_SCORING_V2",
                "INFO",
                summary.scorePercent(),
                notes,
                summary.effectiveMatched(),
                summary.missing(),
                summary.contradictions(),
                summary.pdfRowsDetected(),
                summary.pdfRowsMatched(),
                summary.pdfRowsMissing(),
                raw
        );

        // ------------------------------------------------------------
        // 8) Response
        // ------------------------------------------------------------
        Map<String, Object> out = new HashMap<>();
        out.put("status", "success");
        out.put("requestId", pdf.requestId());
        out.put("accession", pdf.identity().accession());
        out.put("mrn", pdf.identity().mrn());
        out.put("phn", pdf.identity().phn());
        out.put("scorePercent", summary.scorePercent());
        out.put("effectiveMatched", summary.effectiveMatched());
        out.put("missing", summary.missing());
        out.put("contradictions", summary.contradictions());
        out.put("targetGoalElements", summary.targetGoalElements());
        out.put("resolvedPdfPath", pdf.resolvedPdfPath());
        out.put("exclRows", reconCanonical.size());
        out.put("pdfRowsDetected", summary.pdfRowsDetected());
        out.put("pdfRowsMatched", summary.pdfRowsMatched());
        out.put("pdfRowsMissing", summary.pdfRowsMissing());

        return out;
    }
}