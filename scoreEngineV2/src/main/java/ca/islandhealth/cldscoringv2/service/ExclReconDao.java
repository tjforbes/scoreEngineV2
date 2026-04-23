package ca.islandhealth.cldscoringv2.service;

import ca.islandhealth.cldscoringv2.model.ExclReconRow;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class ExclReconDao {

    private final JdbcTemplate exclJdbc;

    public ExclReconDao(@Qualifier("exclJdbc") JdbcTemplate exclJdbc) {
        this.exclJdbc = exclJdbc;
    }

    /**
     * Fetch EXCL results by accession. NUM rows are included.
     */
    public List<ExclReconRow> fetchByAccession(String accession) {
        String sql = """
SELECT DISTINCT
    r.pk_Recon_Result_ID,
    r.Loinc AS loinc,
    l.loinc_descr,
    r.Result AS Result_Value,
    r.Result_Type
FROM dbo.tbl_Recon_Order o
JOIN dbo.tbl_Recon_Result r
  ON r.fk_Recon_Order_ID = o.pk_Recon_Order_ID
JOIN dbo.tbl_Recon_System s
  ON s.pk_Recon_System_ID = o.fk_Recon_System_ID
LEFT JOIN dbo.tbl_Excl_Loinc_Xlate l
  ON l.viha_loinc = r.Loinc
WHERE s.Source_System = 1
  AND s.Recon_System_Descr IN ('GENLAB','RADNET')
  AND o.Accession_Num = ?
""";

        return exclJdbc.query(sql, (rs, i) -> new ExclReconRow(
                rs.getLong("pk_Recon_Result_ID"),
                rs.getString("loinc"),
                rs.getString("loinc_descr"),
                rs.getString("Result_Value"),
                rs.getString("Result_Type")
        ), accession);
    }
}
