package com.costoptimizer.analysis.ai;

import com.costoptimizer.analysis.entity.CostRecord;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ai.provider", havingValue = "openai", matchIfMissing = true)
public class OpenAiProvider implements AiProvider {

    @Value("${ai.api-key}")
    private String apiKey;

    @Value("${ai.openai.model:gpt-4o-mini}")
    private String model;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    private static final String OPENAI_URL = "https://api.openai.com/v1/chat/completions";

    @Override
    public AiAnalysisResult analyze(List<CostRecord> records, String context) {
        String prompt = buildAnalysisPrompt(records, context);
        String json = callOpenAI(prompt);
        return parseResult(json, AiAnalysisResult.class);
    }

    @Override
    public AiForecastResult forecast(List<CostRecord> historicalRecords, int forecastDays) {
        String prompt = buildForecastPrompt(historicalRecords, forecastDays);
        String json = callOpenAI(prompt);
        return parseResult(json, AiForecastResult.class);
    }

    private String callOpenAI(String userPrompt) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey);

        Map<String, Object> body = Map.of(
            "model", model,
            "temperature", 0.2,
            "messages", List.of(
                Map.of("role", "system", "content",
                    "You are an expert cloud cost analyst. Always respond with valid JSON only. " +
                    "No explanation text, no markdown. Pure JSON."),
                Map.of("role", "user", "content", userPrompt)
            )
        );

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        try {
            ResponseEntity<Map> response = restTemplate.exchange(
                OPENAI_URL, HttpMethod.POST, request, Map.class);

            List<Map<String, Object>> choices =
                (List<Map<String, Object>>) response.getBody().get("choices");
            Map<String, Object> message =
                (Map<String, Object>) choices.get(0).get("message");

            return (String) message.get("content");
        } catch (Exception e) {
            log.error("OpenAI API call failed: {}", e.getMessage());
            throw new RuntimeException("AI analysis failed: " + e.getMessage());
        }
    }

    private String buildAnalysisPrompt(List<CostRecord> records, String context) {
        String summary = records.stream()
            .collect(Collectors.groupingBy(
                CostRecord::getServiceName,
                Collectors.summarizingDouble(r -> r.getAmount().doubleValue())
            ))
            .entrySet().stream()
            .map(e -> e.getKey() + ": $" + String.format("%.2f", e.getValue().getSum()))
            .collect(Collectors.joining(", "));

        return """
            Analyze this cloud cost data and return a JSON object with this exact structure:
            {
              "anomalies": [
                {
                  "serviceName": "string",
                  "severity": "LOW|MEDIUM|HIGH|CRITICAL",
                  "rootCause": "string",
                  "explanation": "string",
                  "amountSpike": number,
                  "baselineAmount": number,
                  "spikePct": number
                }
              ],
              "recommendations": [
                {
                  "title": "string",
                  "description": "string",
                  "category": "RIGHT_SIZING|RESERVED|SPOT|UNUSED|STORAGE",
                  "serviceName": "string",
                  "estimatedSavings": number,
                  "priority": "LOW|MEDIUM|HIGH"
                }
              ],
              "summary": "string"
            }
            
            Context: %s
            Cost data (service: total spend): %s
            Record count: %d
            
            Be specific with dollar amounts. Return at least 1 anomaly and 3 recommendations if data warrants it.
            """.formatted(context, summary, records.size());
    }

    private String buildForecastPrompt(List<CostRecord> records, int days) {
        double totalSpend = records.stream()
            .mapToDouble(r -> r.getAmount().doubleValue()).sum();
        int recordDays = Math.max(1, records.size() / 10);

        return """
            Based on historical cloud spend of $%.2f over %d days, forecast costs.
            Return this exact JSON:
            {
              "predicted30Days": number,
              "predicted60Days": number,
              "predicted90Days": number,
              "trend": "INCREASING|STABLE|DECREASING",
              "explanation": "string",
              "dailyBreakdown": [
                { "date": "YYYY-MM-DD", "predictedAmount": number }
              ]
            }
            Forecast for next %d days. Include %d items in dailyBreakdown.
            """.formatted(totalSpend, recordDays, days, Math.min(days, 30));
    }

    private <T> T parseResult(String json, Class<T> type) {
        try {
            // Strip any accidental markdown fences
            String cleaned = json.replaceAll("```json|```", "").trim();
            return objectMapper.readValue(cleaned, type);
        } catch (Exception e) {
            log.error("Failed to parse AI response: {}", e.getMessage());
            log.debug("Raw AI response: {}", json);
            throw new RuntimeException("Failed to parse AI response");
        }
    }
}
