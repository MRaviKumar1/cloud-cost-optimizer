package com.costoptimizer.report.service;

import com.itextpdf.kernel.colors.ColorConstants;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.*;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class PdfGeneratorService {

    private static final DeviceRgb BRAND_BLUE  = new DeviceRgb(0x1a, 0x56, 0xdb);
    private static final DeviceRgb LIGHT_GRAY  = new DeviceRgb(0xf8, 0xf9, 0xfa);
    private static final DeviceRgb DARK_GRAY   = new DeviceRgb(0x37, 0x41, 0x51);
    private static final DeviceRgb GREEN       = new DeviceRgb(0x05, 0x96, 0x69);
    private static final DeviceRgb RED         = new DeviceRgb(0xdc, 0x26, 0x26);

    private static final DateTimeFormatter FMT =
            DateTimeFormatter.ofPattern("MMMM dd, yyyy");

    /**
     * Generate a complete cost report PDF as bytes.
     */
    public byte[] generateCostReport(ReportData data) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();

        try (PdfDocument pdf = new PdfDocument(new PdfWriter(baos));
             Document doc = new Document(pdf)) {

            doc.setMargins(40, 50, 40, 50);

            // ── Cover Header ───────────────────────────────────────
            addHeader(doc, data);

            // ── Executive Summary ──────────────────────────────────
            addSection(doc, "Executive Summary");
            doc.add(new Paragraph(data.aiSummary())
                    .setFontColor(DARK_GRAY)
                    .setFontSize(11)
                    .setMarginBottom(20));

            // ── Cost Overview Table ────────────────────────────────
            addSection(doc, "Cost Overview");
            addCostOverviewTable(doc, data);

            // ── Top Services ───────────────────────────────────────
            addSection(doc, "Top Services by Spend");
            addServicesTable(doc, data.topServices());

            // ── Anomalies ──────────────────────────────────────────
            if (data.anomalies() != null && !data.anomalies().isEmpty()) {
                addSection(doc, "Detected Anomalies");
                addAnomaliesList(doc, data.anomalies());
            }

            // ── Recommendations ────────────────────────────────────
            if (data.recommendations() != null && !data.recommendations().isEmpty()) {
                addSection(doc, "AI Cost-Saving Recommendations");
                addRecommendationsTable(doc, data.recommendations());
            }

            // ── Footer ─────────────────────────────────────────────
            addFooter(doc, data);

        } catch (Exception e) {
            log.error("PDF generation failed: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to generate PDF report", e);
        }

        log.info("PDF report generated: {} bytes", baos.size());
        return baos.toByteArray();
    }

    private void addHeader(Document doc, ReportData data) {
        // Blue banner
        Table banner = new Table(UnitValue.createPercentArray(new float[]{70, 30}))
                .setWidth(UnitValue.createPercentValue(100))
                .setBackgroundColor(BRAND_BLUE)
                .setMarginBottom(24);

        Cell titleCell = new Cell()
                .add(new Paragraph("☁️ Cloud Cost Optimizer")
                        .setFontColor(ColorConstants.WHITE)
                        .setFontSize(20)
                        .setBold())
                .add(new Paragraph("Monthly Cost Report")
                        .setFontColor(ColorConstants.WHITE)
                        .setFontSize(13))
                .setBorder(com.itextpdf.layout.borders.Border.NO_BORDER)
                .setPadding(16);

        Cell dateCell = new Cell()
                .add(new Paragraph(data.periodEnd().format(FMT))
                        .setFontColor(ColorConstants.WHITE)
                        .setFontSize(11)
                        .setTextAlignment(TextAlignment.RIGHT))
                .add(new Paragraph(data.orgName())
                        .setFontColor(ColorConstants.WHITE)
                        .setFontSize(11)
                        .setTextAlignment(TextAlignment.RIGHT)
                        .setBold())
                .setBorder(com.itextpdf.layout.borders.Border.NO_BORDER)
                .setPadding(16)
                .setVerticalAlignment(com.itextpdf.layout.properties.VerticalAlignment.MIDDLE);

        banner.addCell(titleCell);
        banner.addCell(dateCell);
        doc.add(banner);
    }

    private void addSection(Document doc, String title) {
        doc.add(new Paragraph(title)
                .setFontSize(14)
                .setBold()
                .setFontColor(BRAND_BLUE)
                .setMarginTop(20)
                .setMarginBottom(8));
        // Underline divider
        doc.add(new LineSeparator(new com.itextpdf.kernel.pdf.canvas.draw.SolidLine(1))
                .setStrokeColor(BRAND_BLUE)
                .setMarginBottom(12));
    }

    private void addCostOverviewTable(Document doc, ReportData data) {
        Table table = new Table(UnitValue.createPercentArray(new float[]{50, 50}))
                .setWidth(UnitValue.createPercentValue(100))
                .setMarginBottom(20);

        addMetricCell(table, "Total Spend This Month",
                "$" + String.format("%,.2f", data.totalSpendThisMonth()), false);
        addMetricCell(table, "Total Spend Last Month",
                "$" + String.format("%,.2f", data.totalSpendLastMonth()), false);
        addMetricCell(table, "Month-over-Month Change",
                String.format("%+.1f%%", data.spendChangePercent()),
                data.spendChangePercent() > 0);
        addMetricCell(table, "Potential Savings Identified",
                "$" + String.format("%,.2f", data.potentialSavings()), false);

        doc.add(table);
    }

    private void addMetricCell(Table table, String label, String value, boolean isNegative) {
        Cell cell = new Cell()
                .add(new Paragraph(label)
                        .setFontSize(10)
                        .setFontColor(DARK_GRAY))
                .add(new Paragraph(value)
                        .setFontSize(18)
                        .setBold()
                        .setFontColor(isNegative ? RED : BRAND_BLUE))
                .setBackgroundColor(LIGHT_GRAY)
                .setPadding(16)
                .setMargin(4);
        table.addCell(cell);
    }

    private void addServicesTable(Document doc, List<Map<String, Object>> services) {
        Table table = new Table(UnitValue.createPercentArray(new float[]{10, 50, 40}))
                .setWidth(UnitValue.createPercentValue(100))
                .setMarginBottom(20);

        // Header
        for (String h : new String[]{"#", "Service", "Total Cost"}) {
            table.addHeaderCell(new Cell()
                    .add(new Paragraph(h).setBold().setFontColor(ColorConstants.WHITE))
                    .setBackgroundColor(BRAND_BLUE)
                    .setPadding(8));
        }

        int rank = 1;
        for (Map<String, Object> svc : services) {
            boolean alt = rank % 2 == 0;
            DeviceRgb bg = alt ? LIGHT_GRAY : new DeviceRgb(255, 255, 255);

            table.addCell(new Cell()
                    .add(new Paragraph(String.valueOf(rank++)))
                    .setBackgroundColor(bg).setPadding(8));
            table.addCell(new Cell()
                    .add(new Paragraph(String.valueOf(svc.getOrDefault("serviceName", "—"))))
                    .setBackgroundColor(bg).setPadding(8));
            table.addCell(new Cell()
                    .add(new Paragraph("$" + String.format("%,.2f",
                            ((Number) svc.getOrDefault("total", 0)).doubleValue())))
                    .setBackgroundColor(bg).setPadding(8));
        }

        doc.add(table);
    }

    private void addAnomaliesList(Document doc, List<Map<String, Object>> anomalies) {
        for (Map<String, Object> a : anomalies) {
            String severity = String.valueOf(a.getOrDefault("severity", "MEDIUM"));
            DeviceRgb color = switch (severity) {
                case "CRITICAL", "HIGH" -> RED;
                case "MEDIUM"           -> new DeviceRgb(0xd9, 0x77, 0x06);
                default                 -> GREEN;
            };

            doc.add(new Paragraph("⚠ " + a.getOrDefault("serviceName", "Unknown Service")
                    + " — " + severity)
                    .setFontColor(color)
                    .setBold()
                    .setFontSize(11)
                    .setMarginBottom(2));
            doc.add(new Paragraph(String.valueOf(a.getOrDefault("aiExplanation", "")))
                    .setFontColor(DARK_GRAY)
                    .setFontSize(10)
                    .setMarginBottom(10)
                    .setMarginLeft(16));
        }
    }

    private void addRecommendationsTable(Document doc, List<Map<String, Object>> recs) {
        Table table = new Table(UnitValue.createPercentArray(new float[]{40, 30, 15, 15}))
                .setWidth(UnitValue.createPercentValue(100))
                .setMarginBottom(20);

        for (String h : new String[]{"Recommendation", "Service", "Priority", "Est. Savings/mo"}) {
            table.addHeaderCell(new Cell()
                    .add(new Paragraph(h).setBold().setFontColor(ColorConstants.WHITE))
                    .setBackgroundColor(BRAND_BLUE)
                    .setPadding(8));
        }

        int i = 1;
        for (Map<String, Object> r : recs) {
            boolean alt = i++ % 2 == 0;
            DeviceRgb bg = alt ? LIGHT_GRAY : new DeviceRgb(255, 255, 255);

            table.addCell(new Cell()
                    .add(new Paragraph(String.valueOf(r.getOrDefault("title", ""))))
                    .setBackgroundColor(bg).setPadding(8).setFontSize(10));
            table.addCell(new Cell()
                    .add(new Paragraph(String.valueOf(r.getOrDefault("serviceName", "—"))))
                    .setBackgroundColor(bg).setPadding(8).setFontSize(10));
            table.addCell(new Cell()
                    .add(new Paragraph(String.valueOf(r.getOrDefault("priority", "MEDIUM"))))
                    .setBackgroundColor(bg).setPadding(8).setFontSize(10));
            table.addCell(new Cell()
                    .add(new Paragraph("$" + String.format("%,.0f",
                            ((Number) r.getOrDefault("estimatedSavings", 0)).doubleValue())))
                    .setBackgroundColor(bg).setPadding(8).setFontSize(10)
                    .setFontColor(GREEN));
        }

        doc.add(table);
    }

    private void addFooter(Document doc, ReportData data) {
        doc.add(new LineSeparator(new com.itextpdf.kernel.pdf.canvas.draw.SolidLine(0.5f))
                .setStrokeColor(new DeviceRgb(0xcc, 0xcc, 0xcc))
                .setMarginTop(30));
        doc.add(new Paragraph("Generated by Cloud Cost Optimizer AI  •  " +
                ZonedDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z")))
                .setFontSize(9)
                .setFontColor(new DeviceRgb(0x9c, 0xa3, 0xaf))
                .setTextAlignment(TextAlignment.CENTER)
                .setMarginTop(8));
    }

    // ── Data record passed into PDF generator ─────────────────

    public record ReportData(
            String orgName,
            ZonedDateTime periodStart,
            ZonedDateTime periodEnd,
            String aiSummary,
            double totalSpendThisMonth,
            double totalSpendLastMonth,
            double spendChangePercent,
            double potentialSavings,
            List<Map<String, Object>> topServices,
            List<Map<String, Object>> anomalies,
            List<Map<String, Object>> recommendations
    ) {}
}
