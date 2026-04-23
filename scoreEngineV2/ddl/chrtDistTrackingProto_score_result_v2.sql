-- CLD Scoring V2 results (PDF-first proof semantics)
CREATE TABLE dbo.cld_score_result_v2 (
    request_id BIGINT NOT NULL PRIMARY KEY,
    accession_normalized VARCHAR(32) NULL,
    match_id BIGINT NOT NULL DEFAULT(0),
    profile VARCHAR(64) NULL,
    verdict VARCHAR(16) NULL,

    score DECIMAL(18,4) NOT NULL, -- percent-of-goal
    notes NVARCHAR(4000) NULL,

    matched DECIMAL(18,4) NOT NULL DEFAULT(0), -- effectiveMatched
    missing INT NOT NULL DEFAULT(0),           -- PDF rows missing in EXCL
    contradictions INT NOT NULL DEFAULT(0),

    pdf_rows_detected INT NOT NULL DEFAULT(0),
    pdf_rows_matched  INT NOT NULL DEFAULT(0),
    pdf_rows_missing  INT NOT NULL DEFAULT(0),

    raw_json NVARCHAR(MAX) NULL,
    created_at_utc DATETIME2(3) NOT NULL DEFAULT SYSUTCDATETIME(),
    updated_at_utc DATETIME2(3) NOT NULL DEFAULT SYSUTCDATETIME()
);
GO

CREATE OR ALTER PROCEDURE dbo.pr_upsert_cld_score_result_v2
    @request_id BIGINT,
    @accession VARCHAR(32) = NULL,
    @match_id BIGINT,
    @profile VARCHAR(64) = NULL,
    @verdict VARCHAR(16) = NULL,
    @score DECIMAL(18,4),
    @notes NVARCHAR(4000) = NULL,
    @matched DECIMAL(18,4),
    @missing INT,
    @contradictions INT,
    @pdf_rows_detected INT,
    @pdf_rows_matched  INT,
    @pdf_rows_missing  INT,
    @raw_json NVARCHAR(MAX) = NULL
AS
BEGIN
    SET NOCOUNT ON;

    MERGE dbo.cld_score_result_v2 AS tgt
    USING (SELECT @request_id AS request_id) AS src
    ON tgt.request_id = src.request_id
    WHEN MATCHED THEN
        UPDATE SET
            accession_normalized = @accession,
            match_id = @match_id,
            profile = @profile,
            verdict = @verdict,
            score = @score,
            notes = @notes,
            matched = @matched,
            missing = @missing,
            contradictions = @contradictions,
            pdf_rows_detected = @pdf_rows_detected,
            pdf_rows_matched = @pdf_rows_matched,
            pdf_rows_missing = @pdf_rows_missing,
            raw_json = @raw_json,
            updated_at_utc = SYSUTCDATETIME()
    WHEN NOT MATCHED THEN
        INSERT (
            request_id, accession_normalized, match_id, profile, verdict,
            score, notes, matched, missing, contradictions,
            pdf_rows_detected, pdf_rows_matched, pdf_rows_missing,
            raw_json
        )
        VALUES (
            @request_id, @accession, @match_id, @profile, @verdict,
            @score, @notes, @matched, @missing, @contradictions,
            @pdf_rows_detected, @pdf_rows_matched, @pdf_rows_missing,
            @raw_json
        );
END;
GO
