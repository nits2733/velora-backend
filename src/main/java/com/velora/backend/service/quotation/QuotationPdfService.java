package com.velora.backend.service.quotation;

import com.velora.backend.entity.commercial.CommercialSettings;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationLineItem;
import com.velora.backend.entity.quotation.QuotationStatus;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Renders the CUSTOMER-FACING quotation as a PDF. It reads only what the customer may see - lines (including the
 * discount line), total, terms, validity - and never touches cost lines, margin, approval or internal notes, so
 * there is nothing internal for it to leak. Tax is printed only as the configured statement: no rate is assumed.
 */
@Service
public class QuotationPdfService {

    private static final PDType1Font REGULAR = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDType1Font BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private static final Color BRAND = new Color(0x1F, 0x4D, 0x3C);
    private static final Color MUTED = new Color(0x66, 0x66, 0x66);
    private static final float MARGIN = 48;
    private static final float WIDTH = PDRectangle.A4.getWidth();
    private static final float HEIGHT = PDRectangle.A4.getHeight();
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private static final String DEFAULT_COMPANY = "Grihvasu Home Services Pvt. Ltd.";

    public byte[] render(Quotation q, CommercialSettings s) {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            new Writer(doc, q.getStatus() == QuotationStatus.DRAFT).document(q, s);
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not build the quotation PDF", e);
        }
    }

    private static final class Writer {
        private final PDDocument doc;
        private final boolean draft;
        private PDPage page;
        private PDPageContentStream cs;
        private float y;
        private int pageNo;

        Writer(PDDocument doc, boolean draft) {
            this.doc = doc;
            this.draft = draft;
        }

        void document(Quotation q, CommercialSettings s) throws IOException {
            newPage();
            // Header band
            fill(0, HEIGHT - 70, WIDTH, 70, BRAND);
            text(MARGIN, HEIGHT - 38, BOLD, 20, Color.WHITE, orDefault(s.getCompanyName(), DEFAULT_COMPANY));
            text(MARGIN, HEIGHT - 56, REGULAR, 10, Color.WHITE, "QUOTATION");
            y = HEIGHT - 96;

            List<String> company = new ArrayList<>();
            addIf(company, s.getCompanyAddress());
            addIf(company, s.getCompanyPhone());
            addIf(company, s.getCompanyEmail());
            if (s.getCompanyTaxId() != null && !s.getCompanyTaxId().isBlank()) {
                company.add("Tax ID: " + s.getCompanyTaxId());
            }
            float top = y;
            for (String line : company) {
                for (String w : wrap(line, REGULAR, 9, 250)) {
                    text(MARGIN, y, REGULAR, 9, MUTED, w);
                    y -= 12;
                }
            }
            float afterCompany = y;
            y = top;
            float rx = WIDTH - MARGIN - 190;
            kv(rx, "Quotation no.", "QT-" + q.getId() + (q.getRevision() > 1 ? "  (rev. " + q.getRevision() + ")" : ""));
            kv(rx, "Date", DATE.format((q.getSentAt() != null ? q.getSentAt() : q.getUpdatedAt() != null ? q.getUpdatedAt() : Instant.now()).atZone(ZONE)));
            if (q.getValidUntil() != null) {
                kv(rx, "Valid until", DATE.format(q.getValidUntil().atZone(ZONE)));
            }
            kv(rx, "Request", "GRV-" + q.getBooking().getId());
            y = Math.min(y, afterCompany) - 14;

            heading("Prepared for");
            text(MARGIN, y, BOLD, 11, Color.BLACK, q.getBooking().getCustomer().getFullName());
            y -= 14;
            if (q.getBooking().getLocation() != null && !q.getBooking().getLocation().isBlank()) {
                for (String w : wrap(q.getBooking().getLocation(), REGULAR, 10, WIDTH - 2 * MARGIN)) {
                    text(MARGIN, y, REGULAR, 10, Color.BLACK, w);
                    y -= 13;
                }
            }
            if (q.getBooking().getCategory() != null) {
                text(MARGIN, y, REGULAR, 10, MUTED, "Service: " + q.getBooking().getCategory().getName());
                y -= 13;
            }
            y -= 10;

            if (q.getNotes() != null && !q.getNotes().isBlank()) {
                heading("Scope");
                paragraph(q.getNotes(), 10);
                y -= 6;
            }

            heading("Items");
            tableHeader();
            int n = 0;
            for (QuotationLineItem item : q.getLineItems()) {
                row(++n, item);
            }
            rule();
            y -= 4;
            text(WIDTH - MARGIN - 220, y, BOLD, 12, BRAND, "Total");
            textRight(WIDTH - MARGIN, y, BOLD, 12, BRAND, money(q.getTotalAmount()));
            y -= 26;

            if (q.getPaymentTerms() != null && !q.getPaymentTerms().isBlank()) {
                heading("Payment terms");
                paragraph(q.getPaymentTerms(), 10);
                y -= 6;
            }
            if (s.getTaxStatement() != null && !s.getTaxStatement().isBlank()) {
                heading("Tax");
                paragraph(s.getTaxStatement(), 10);
                y -= 6;
            }
            if (s.getTermsAndConditions() != null && !s.getTermsAndConditions().isBlank()) {
                heading("Terms and conditions");
                paragraph(s.getTermsAndConditions(), 9);
            }
            cs.close();
        }

        private void tableHeader() throws IOException {
            fill(MARGIN, y - 4, WIDTH - 2 * MARGIN, 18, new Color(0xEE, 0xF3, 0xF0));
            text(MARGIN + 4, y, BOLD, 9, Color.BLACK, "#");
            text(MARGIN + 24, y, BOLD, 9, Color.BLACK, "Description");
            textRight(WIDTH - MARGIN - 190, y, BOLD, 9, Color.BLACK, "Qty");
            textRight(WIDTH - MARGIN - 100, y, BOLD, 9, Color.BLACK, "Rate");
            textRight(WIDTH - MARGIN - 4, y, BOLD, 9, Color.BLACK, "Amount");
            y -= 20;
        }

        private void row(int n, QuotationLineItem item) throws IOException {
            List<String> desc = wrap(item.getDescription(), REGULAR, 10, WIDTH - 2 * MARGIN - 24 - 210);
            ensure(desc.size() * 13 + 8);
            float top = y;
            text(MARGIN + 4, top, REGULAR, 10, Color.BLACK, String.valueOf(n));
            for (String w : desc) {
                text(MARGIN + 24, y, REGULAR, 10, Color.BLACK, w);
                y -= 13;
            }
            if (item.getQuantity() != null) {
                textRight(WIDTH - MARGIN - 190, top, REGULAR, 10, Color.BLACK,
                        item.getQuantity().stripTrailingZeros().toPlainString() + (item.getUnit() == null ? "" : " " + item.getUnit()));
            }
            if (item.getUnitPrice() != null) {
                textRight(WIDTH - MARGIN - 100, top, REGULAR, 10, Color.BLACK, money(item.getUnitPrice()));
            }
            textRight(WIDTH - MARGIN - 4, top, REGULAR, 10, Color.BLACK, money(item.getAmount()));
            y -= 6;
        }

        private void kv(float x, String k, String v) throws IOException {
            text(x, y, REGULAR, 9, MUTED, k);
            textRight(WIDTH - MARGIN, y, BOLD, 10, Color.BLACK, v);
            y -= 14;
        }

        private void heading(String h) throws IOException {
            ensure(40);
            text(MARGIN, y, BOLD, 10, BRAND, h.toUpperCase(Locale.ROOT));
            y -= 14;
        }

        private void paragraph(String t, float size) throws IOException {
            for (String para : t.split("\n")) {
                for (String w : wrap(para, REGULAR, size, WIDTH - 2 * MARGIN)) {
                    ensure(size + 6);
                    text(MARGIN, y, REGULAR, size, Color.BLACK, w);
                    y -= size + 3;
                }
            }
        }

        private void rule() throws IOException {
            cs.setStrokingColor(new Color(0xCC, 0xCC, 0xCC));
            cs.moveTo(MARGIN, y + 8);
            cs.lineTo(WIDTH - MARGIN, y + 8);
            cs.stroke();
        }

        private void ensure(float needed) throws IOException {
            if (y - needed < MARGIN + 20) {
                cs.close();
                newPage();
                y = HEIGHT - MARGIN;
            }
        }

        private void newPage() throws IOException {
            page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            cs = new PDPageContentStream(doc, page);
            pageNo++;
            if (draft) {
                cs.beginText();
                cs.setFont(BOLD, 72);
                cs.setNonStrokingColor(new Color(0xE6, 0xE6, 0xE6));
                cs.setTextMatrix(org.apache.pdfbox.util.Matrix.getRotateInstance(Math.toRadians(40), 110, 280));
                cs.showText("DRAFT");
                cs.endText();
            }
            text(WIDTH / 2 - 20, 28, REGULAR, 8, MUTED, "Page " + pageNo);
        }

        private void fill(float x, float yy, float w, float h, Color c) throws IOException {
            cs.setNonStrokingColor(c);
            cs.addRect(x, yy, w, h);
            cs.fill();
        }

        private void text(float x, float yy, PDType1Font f, float size, Color c, String t) throws IOException {
            cs.beginText();
            cs.setFont(f, size);
            cs.setNonStrokingColor(c);
            cs.newLineAtOffset(x, yy);
            cs.showText(safe(t));
            cs.endText();
        }

        private void textRight(float xRight, float yy, PDType1Font f, float size, Color c, String t) throws IOException {
            float w = f.getStringWidth(safe(t)) / 1000 * size;
            text(xRight - w, yy, f, size, c, t);
        }
    }

    /** Helvetica (WinAnsi) cannot draw every character; anything it cannot becomes '?' instead of failing the PDF. */
    static String safe(String t) {
        StringBuilder b = new StringBuilder();
        for (char ch : t.replace("\t", " ").toCharArray()) {
            try {
                REGULAR.encode(String.valueOf(ch));
                b.append(ch);
            } catch (Exception e) {
                b.append('?');
            }
        }
        return b.toString();
    }

    static List<String> wrap(String text, PDType1Font font, float size, float maxWidth) throws IOException {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : safe(text).split("\\s+")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (font.getStringWidth(candidate) / 1000 * size > maxWidth && line.length() > 0) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (line.length() > 0) {
            lines.add(line.toString());
        }
        return lines;
    }

    static String money(BigDecimal v) {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.of("en", "IN"));
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        return "Rs. " + f.format(v);
    }

    private static String orDefault(String v, String fallback) {
        return v == null || v.isBlank() ? fallback : v;
    }

    private static void addIf(List<String> l, String v) {
        if (v != null && !v.isBlank()) {
            l.add(v);
        }
    }
}
