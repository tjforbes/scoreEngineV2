package ca.islandhealth.cldscoringv2.service;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class LoincCodesDao {
    private final JdbcTemplate chrtJdbc;
    private final Map<String, String> cache = new ConcurrentHashMap<>();

    public LoincCodesDao(@Qualifier("chrtJdbc") JdbcTemplate chrtJdbc) {
        this.chrtJdbc = chrtJdbc;
    }

    public String resolveNarrativeByLoinc(String loinc) {
        if (loinc == null || loinc.isBlank()) return null;
        String key = loinc.trim();
        return cache.computeIfAbsent(key, k -> {
            // Prefer the most “human” column first; fall back conservatively
            String sql = """
                SELECT TOP (1)
                    COALESCE(CONCEPTDESCRIPTION, DESCRIPTION, TITLE, PURPOSE, NAME) AS descr
                FROM dbo.loinc_codes
                WHERE NAME = ?
            """;
            try {
                return chrtJdbc.query(sql, rs -> rs.next() ? rs.getString("descr") : null, k);
            } catch (Exception e) {
                return null;
            }
        });
    }
}