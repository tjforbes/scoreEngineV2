### CLDScoringV2

**Source-only** evolution of CLDScoringV1.

#### V2 semantic model (critical)
- **PDF is the proof artifact**.
- EXCL_Recon is used for **verification** (and to generate reasonable pattern strings like LOINC descriptions).
- Scoring is **PDF-first**: only claims detected in the PDF are verified against EXCL_Recon.
- Partial PDFs are valid proof fragments; they are **not penalized** for EXCL rows not present in that PDF.

#### What it does
- Receives a `fileName` (e.g., `p3034-<requestId>.pdf`).
- Extracts ACCESSION + optional MRN/PHN from PDF text.
- Fetches EXCL_Recon rows **by accession** (same as V1).
- Parses candidate result rows from the PDF and attempts to match each to EXCL_Recon.
- Produces percent-of-goal scoring based on matched evidence.
- Persists results to a new contract: **dbo.cld_score_result_v2** via **dbo.pr_upsert_cld_score_result_v2**.

#### Build
Requires Java 17.

```bash
mvn clean package
```

Output:
- `target/CLDScoringV2.war`

#### Run
```bash
mvn spring-boot:run
```

Ping:
```bash
curl http://localhost:8080/api/v2/ping
```

Score:
```bash
curl -X POST http://localhost:8080/api/v2/score-genlab   -H "Content-Type: application/json"   -d '{"fileName":"p3034-365543907.pdf","targetGoalElements":10}'
```

#### Database objects
Run `ddl/chrtDistTrackingProto_score_result_v2.sql` on `chrtDistTrackingProto`.
