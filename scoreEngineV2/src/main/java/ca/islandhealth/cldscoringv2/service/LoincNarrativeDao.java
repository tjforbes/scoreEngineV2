package ca.islandhealth.cldscoringv2.service;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Resolves human‑readable analyte narratives for LOINC codes
 * using chrtDistTrackingProto.dbo.loinc_codes.
 *
 * This is intentionally separate from EXCL_Recon access:
 *  - EXCL_Recon tells us WHAT was sent
 *  - loinc_codes tells us HOW humans describe it
 *
 * Used to bridge PDF narrative labels to EXCL LOINC rows
 * when loinc_descr is NULL in EXCL_Recon.
 */
@Repository
public class LoincNarrativeDao {

    private final JdbcTemplate chrtJdbc;

    public LoincNarrativeDao(@Qualifier("chrtJdbc") JdbcTemplate chrtJdbc) {
        this.chrtJdbc = chrtJdbc;
    }

    /**
     * Resolve a human‑readable narrative for a LOINC code.
     *
     * Example:
     *   Input : "751-8"
     *   Output: "Neutrophils"
     *
     * @param loinc LOINC code from EXCL_Recon (e.g., 751-8)
     * @return narrative description or null if not found
     */
    public String resolveNarrative(String loinc) {
        if (loinc == null || loinc.isBlank()) {
            return null;
        }

        return chrtJdbc.query(
                """
                SELECT TOP (1)
                       COALESCE(DESCRIPTION, TITLE, PURPOSE)
                FROM dbo.loinc_codes
                WHERE NAME = ?
                """,
                rs -> rs.next() ? rs.getString(1) : null,
                loinc.trim()
        );
    }
}