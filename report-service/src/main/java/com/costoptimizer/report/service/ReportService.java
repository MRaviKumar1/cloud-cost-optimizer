package com.costoptimizer.report.service;

import com.costoptimizer.report.entity.Report;
import com.costoptimizer.report.repository.ReportRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReportService {

    private final ReportRepository reportRepository;
    private final PdfGeneratorService pdfGenerator;
    private final JavaMailSender mailSender;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${ai.api-key:}")
    private String aiApiKey;

    @Value("${spring.mail.username:noreply@costoptimizer.com}")
    private String fromEmail;

    // Demo org for scheduled reports
    private static final UUID DEMO_ORG_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000001");

    // ── Scheduled: generate monthly report on 1st of each month ──

    @Scheduled(cron = "0 0 8 1 * *") // 08:00 on 1st of every month
    public void generateMonthlyReports() {
        log.info("📊 Generating monthly cost reports...");
        // In production: query all active orgs
        generateReportForOrg(DEMO_ORG_ID, "MONTHLY", null);
    }

    // ── On-demand report generation ───────────────────────────────

    @Transactional
    public Report generateReportForOrg(UUID orgId, String type, String recipientEmail) {
        ZonedDateTime now   = ZonedDateTime.now();
        ZonedDateTime start = now.minusDays(30);

        // Create report record
        Report report = Report.builder()
                .orgId(orgId)
                .title("Cost Report — " + now.format(DateTimeFormatter.ofPattern("MMMM yyyy")))
                .reportType(type)
                .periodStart(start)
                .periodEnd(now)
                .status(Report.Status.GENERATING)
                .build();
        report = reportRepository.save(report);

        try {
            // Build report data (in production, call analysis-service API)
            PdfGeneratorService.ReportData data = buildReportData(orgId, start, now);

            // Generate PDF bytes
            byte[] pdfBytes = pdfGenerator.generateCostReport(data);

            // Save file path (in production, upload to S3/Azure Blob)
            String fileName = "report-" + orgId + "-" + now.toEpochSecond() + ".pdf";
            String filePath = "/tmp/" + fileName; // local for demo

            // Update report record
            report.setFilePath(filePath);
            report.setAiSummary(data.aiSummary());
            report.setStatus(Report.Status.COMPLETED);
            report.setGeneratedAt(ZonedDateTime.now());
            report = reportRepository.save(report);

            // Email the report if recipient provided
            if (recipientEmail != null && !recipientEmail.isBlank()) {
                emailReport(recipientEmail, data.orgName(), fileName, pdfBytes);
            }

            log.info("✅ Report generated for org {}: {} bytes", orgId, pdfBytes.length);

        } catch (Exception e) {
            log.error("Report generation failed for org {}: {}", orgId, e.getMessage(), e);
            report.setStatus(Report.Status.FAILED);
            reportRepository.save(report);
        }

        return report;
    }

    public List<Report> getReports(UUID orgId) {
        return reportRepository.findByOrgIdOrderByCreatedAtDesc(orgId);
    }

    public Report getReport(UUID reportId, UUID orgId) {
        return reportRepository.findById(reportId)
                .filter(r -> r.getOrgId().equals(orgId))
                .orElseThrow(() -> new NoSuchElementException("Report not found: " + reportId));
    }

    // ── Private helpers ───────────────────────────────────────────

    private PdfGeneratorService.ReportData buildReportData(
            UUID orgId, ZonedDateTime start, ZonedDateTime end) {

        // In production: call the analysis-service REST API
        // For demo: build realistic mock data
        double thisMonth = 12_450.30 + (Math.random() * 2000 - 1000);
        double lastMonth = 11_200.00;
        double change    = ((thisMonth - lastMonth) / lastMonth) * 100;
        double savings   = 2_340.00;

        String aiSummary = generateAiSummary(thisMonth, lastMonth, change, savings);

        List<Map<String, Object>> topServices = List.of(
            Map.of("serviceName", "EC2",          "total", 4200.50),
            Map.of("serviceName", "RDS",          "total", 2100.25),
            Map.of("serviceName", "S3",           "total",  980.10),
            Map.of("serviceName", "ECS",          "total",  750.40),
            Map.of("serviceName", "ElastiCache",  "total",  430.05)
        );

        List<Map<String, Object>> anomalies = List.of(
            Map.of("serviceName",   "EC2",
                   "severity",      "HIGH",
                   "aiExplanation", "EC2 costs spiked 340% on March 15th. Root cause: " +
                                    "auto-scaling group triggered 45 additional instances " +
                                    "during a traffic surge. Consider setting max instance " +
                                    "limits and reviewing scaling policies.")
        );

        List<Map<String, Object>> recommendations = List.of(
            Map.of("title", "Switch EC2 to Reserved Instances",
                   "serviceName", "EC2",
                   "priority", "HIGH",
                   "estimatedSavings", 1260.0),
            Map.of("title", "Enable S3 Intelligent Tiering",
                   "serviceName", "S3",
                   "priority", "MEDIUM",
                   "estimatedSavings", 294.0),
            Map.of("title", "Rightsize Underutilized RDS Instances",
                   "serviceName", "RDS",
                   "priority", "HIGH",
                   "estimatedSavings", 786.0)
        );

        return new PdfGeneratorService.ReportData(
                "Demo Organization",
                start, end,
                aiSummary,
                thisMonth, lastMonth, change, savings,
                topServices, anomalies, recommendations
        );
    }

    private String generateAiSummary(double thisMonth, double lastMonth,
                                      double change, double savings) {
        if (aiApiKey == null || aiApiKey.isBlank() || aiApiKey.startsWith("your-")) {
            // Fallback summary when no AI key configured
            return String.format(
                "This month your cloud spend totalled $%,.2f, a %.1f%% %s compared to " +
                "last month's $%,.2f. EC2 and RDS remain your top cost drivers. " +
                "Our AI analysis identified $%,.2f in potential monthly savings through " +
                "Reserved Instance commitments and right-sizing underutilized resources. " +
                "One high-severity anomaly was detected requiring immediate attention.",
                thisMonth, Math.abs(change), change > 0 ? "increase" : "decrease",
                lastMonth, savings);
        }

        // Real OpenAI call for summary
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(aiApiKey);

            String prompt = String.format(
                "Write a 3-sentence executive summary for a cloud cost report. " +
                "This month: $%,.2f (%.1f%% change from last month's $%,.2f). " +
                "Potential savings: $%,.2f. Keep it professional and actionable.",
                thisMonth, change, lastMonth, savings);

            Map<String, Object> body = Map.of(
                "model", "gpt-4o-mini",
                "messages", List.of(
                    Map.of("role", "user", "content", prompt)
                )
            );

            ResponseEntity<Map> response = restTemplate.exchange(
                "https://api.openai.com/v1/chat/completions",
                HttpMethod.POST,
                new HttpEntity<>(body, headers),
                Map.class);

            List<Map<String, Object>> choices =
                (List<Map<String, Object>>) response.getBody().get("choices");
            Map<String, Object> message =
                (Map<String, Object>) choices.get(0).get("message");
            return (String) message.get("content");

        } catch (Exception e) {
            log.warn("AI summary generation failed, using fallback: {}", e.getMessage());
            return "Cloud cost report generated for the current period. " +
                   "Please review the detailed breakdown below.";
        }
    }

    private void emailReport(String to, String orgName, String fileName, byte[] pdfBytes) {
        try {
            var message = mailSender.createMimeMessage();
            var helper  = new MimeMessageHelper(message, true);

            helper.setFrom(fromEmail);
            helper.setTo(to);
            helper.setSubject("☁️ Your Monthly Cloud Cost Report — " + orgName);
            helper.setText("""
                Hi,

                Your monthly cloud cost report is ready. Please find it attached.

                Key highlights are included in the PDF, with AI-generated insights
                and actionable cost-saving recommendations.

                — Cloud Cost Optimizer AI
                """);

            helper.addAttachment(fileName, new ByteArrayResource(pdfBytes),
                    MediaType.APPLICATION_PDF_VALUE);

            mailSender.send(message);
            log.info("Report emailed to: {}", to);

        } catch (Exception e) {
            log.error("Failed to email report to {}: {}", to, e.getMessage());
        }
    }
}
