package ca.islandhealth.cldscoringv2.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ScoreResultWriterV2 {

    private final JdbcTemplate chrtJdbc;
    private final ObjectMapper om = new ObjectMapper();

    public ScoreResultWriterV2(@Qualifier("chrtJdbc") JdbcTemplate chrtJdbc) {
        this.chrtJdbc = chrtJdbc;
    }

    public void upsert(long requestId,
                       String accession,
                       long matchId,
                       String profile,
                       String verdict,
                       double scorePercent,
                       String notes,
                       double effectiveMatched,
                       int missing,
                       int contradictions,
                       int pdfRowsDetected,
                       int pdfRowsMatched,
                       int pdfRowsMissing,
                       Object rawPayload) throws Exception {

        String rawJson = rawPayload == null ? null : om.writerWithDefaultPrettyPrinter().writeValueAsString(rawPayload);

        chrtJdbc.update(
                "{call dbo.pr_upsert_cld_score_result_v2(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)}",
                requestId,
                accession,
                matchId,
                profile,
                verdict,
                scorePercent,
                notes,
                effectiveMatched,
                missing,
                contradictions,
                pdfRowsDetected,
                pdfRowsMatched,
                pdfRowsMissing,
                rawJson
        );
    }
}
