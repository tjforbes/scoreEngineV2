package ca.islandhealth.cldscoringv2.service;

import ca.islandhealth.cldscoringv2.config.V2ScoringProperties;
import ca.islandhealth.cldscoringv2.model.PdfIdentity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class PdfTextExtractorV2 {

    @Value("${pdf.share-root}")
    private String shareRoot;

    @Value("${pdf.file-name-pattern:(?i)^p3034-(\\d+)\\.pdf$}")
    private String fileNamePattern;

    @Value("${poppler.pdftotext-path}")
    private String pdftotextPath;

    private final V2ScoringProperties props;

    public PdfTextExtractorV2(V2ScoringProperties props) {
        this.props = props;
    }

    private static final Pattern ACCESSION = Pattern.compile(
            "(?i)\\bACCESSION\\b\\s*[:：]\\s*([0-9][0-9\\-\\u2010\\u2011\\u2012\\u2013\\u2014\\u2015\\u2212\\uFF0D]+)"
    );

    private static final Pattern UNICODE_DASHES = Pattern.compile("[\\u2010\\u2011\\u2012\\u2013\\u2014\\u2015\\u2212\\uFF0D]");

    public record Result(long requestId, PdfIdentity identity, List<String> lines, String resolvedPdfPath) {}

    public Result extract(String fileName) throws Exception {
        long requestId = parseRequestId(fileName);

        File pdf = new File(new File(shareRoot), fileName);
        if (!pdf.exists()) {
            throw new IllegalArgumentException("PDF not found: " + pdf.getAbsolutePath());
        }

        File tempDir = new File(System.getProperty("java.io.tmpdir"), "cld_pdf_text_" + System.currentTimeMillis());
        if (!tempDir.mkdirs() && !tempDir.isDirectory()) {
            throw new IOException("Cannot create temp dir: " + tempDir);
        }

        File outTxt = new File(tempDir, fileName.replaceFirst("(?i)\\.pdf$", ".txt"));

        ProcessBuilder pb = new ProcessBuilder(
                pdftotextPath,
                "-layout",
                "-nopgbrk",
                "-enc",
                "UTF-8",
                pdf.getAbsolutePath(),
                outTxt.getAbsolutePath()
        );
        pb.redirectErrorStream(true);
        Process p = pb.start();

        try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            while (br.readLine() != null) { /* drain */ }
        }

        int code = p.waitFor();
        if (code != 0 || !outTxt.exists()) {
            throw new IOException("pdftotext failed (exit=" + code + ") or produced no output for: " + pdf.getAbsolutePath());
        }

        List<String> lines = Files.readAllLines(outTxt.toPath(), StandardCharsets.UTF_8);

        String accession = findFirst(lines, ACCESSION);
        accession = normalizeDashes(accession);

        Pattern mrnP = (props.getMrnPattern() == null || props.getMrnPattern().isBlank())
                ? null : Pattern.compile(props.getMrnPattern());
        Pattern phnP = (props.getPhnPattern() == null || props.getPhnPattern().isBlank())
                ? null : Pattern.compile(props.getPhnPattern());

        String mrn = (mrnP == null) ? null : findFirst(lines, mrnP);
        String phn = (phnP == null) ? null : findFirst(lines, phnP);

        // Normalize PHN to digits-only (PDF may contain hyphens/spaces) [1](https://healthbc-my.sharepoint.com/personal/john_forbes_islandhealth_ca/Documents/Microsoft%20Copilot%20Chat%20Files/p3034-528340342.pdf)[2](https://healthbc-my.sharepoint.com/personal/john_forbes_islandhealth_ca/Documents/Microsoft%20Copilot%20Chat%20Files/p3034-528340342.pdf?web=1)
        if (phn != null) {
            phn = phn.replaceAll("\\D", "");
            if (phn.length() < 9 || phn.length() > 10) {
                phn = null;
            }
        }

        try { Files.deleteIfExists(outTxt.toPath()); } catch (Exception ignored) {}
        try { Files.deleteIfExists(tempDir.toPath()); } catch (Exception ignored) {}

        if (accession == null || accession.isBlank()) {
            throw new IllegalStateException("ACCESSION not found in PDF text for: " + fileName);
        }

        return new Result(requestId, new PdfIdentity(accession, mrn, phn), lines, pdf.getAbsolutePath());
    }

    private long parseRequestId(String fileName) {
        Pattern p = Pattern.compile(fileNamePattern);
        Matcher m = p.matcher(fileName);
        if (!m.find()) {
            throw new IllegalArgumentException("Filename does not match pattern: " + fileNamePattern + " fileName=" + fileName);
        }
        return Long.parseLong(m.group(1));
    }

    private static String findFirst(List<String> lines, Pattern p) {
        for (String line : lines) {
            if (line == null) continue;
            Matcher m = p.matcher(line);
            if (m.find()) return m.group(1);
        }
        return null;
    }

    private static String normalizeDashes(String s) {
        if (s == null) return null;
        return UNICODE_DASHES.matcher(s).replaceAll("-");
    }
}