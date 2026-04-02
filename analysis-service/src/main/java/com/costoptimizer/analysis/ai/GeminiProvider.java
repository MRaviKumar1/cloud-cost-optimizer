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
@ConditionalOnProperty(name = "ai.provider", havingValue = "gemini")
public class GeminiProvider implements AiProvider {

    @Value("${ai.api-key}")
    private String apiKey;

    @Value("${ai.gemini.model:gemini-1.5-flash}")
    private String model;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Override
    public AiAnalysisResult analyze(List<CostRecord> records, String context) {
        String prompt = buildAnalysisPrompt(records, context);
        String json = callGemini(prompt);
        return parseResult(json, AiAnalysisResult.class);
    }

    @Override
    public AiForecastResult forecast(List<CostRecord> records, int forecastDays) {
        String prompt = buildForecastPrompt(records, forecastDays);
        String json = callGemini(prompt);
        return parseResult(json, AiForecastResult.class);
    }

    private String callGemini(String prompt) {
        String url = "https://generativelanguage.googleapis.com/v1beta/models/"
            + model + ":generateContent?key=" + apiKey;

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> body = Map.of(
            "contents", List.of(Map.of(
                "parts", List.of(Map.of("text",
                    "You are an expert cloud cost analyst. Respond with valid JSON only.\n\n" + prompt))
            )),
            "generationConfig", Map.of(
                "temperature", 0.2,
                "responseMimeType", "application/json"
            )
        );

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        try {
            ResponseEntity<Map> response = restTemplate.exchange(
                url, HttpMethod.POST, request, Map.class);

            List<Map<String, Object>> candidates =
                (List<Map<String, Object>>) response.getBody().get("candidates");
            Map<String, Object> content =
                (Map<String, Object>) candidates.get(0).get("content");
            List<Map<String, Object>> parts =
                (List<Map<String, Object>>) content.get("parts");

            return (String) parts.get(0).get("text");
        } catch (Exception e) {
            log.error("Gemini API call failed: {}", e.getMessage());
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
            Analyze cloud costs and return JSON:
            {
              "anomalies": [{"serviceName":"","severity":"LOW|MEDIUM|HIGH|CRITICAL",
                "rootCause":"","explanation":"","amountSpike":0,"baselineAmount":0,"spikePct":0}],
              "recommendations": [{"title":"","description":"","category":"RIGHT_SIZING|RESERVED|SPOT|UNUSED|STORAGE",
                "serviceName":"","estimatedSavings":0,"priority":"LOW|MEDIUM|HIGH"}],
              "summary": ""
            }
            Context: %s
            Data: %s
            """.formatted(context, summary);
    }

    private String buildForecastPrompt(List<CostRecord> records, int days) {
        double total = records.stream().mapToDouble(r -> r.getAmount().doubleValue()).sum();
        return """
            Forecast cloud costs. Historical spend: $%.2f. Return JSON:
            {"predicted30Days":0,"predicted60Days":0,"predicted90Days":0,
             "trend":"INCREASING|STABLE|DECREASING","explanation":"",
             "dailyBreakdown":[{"date":"YYYY-MM-DD","predictedAmount":0}]}
            Forecast %d days. Include 30 items in dailyBreakdown.
            """.formatted(total, days);
    }

    private <T> T parseResult(String json, Class<T> type) {
        try {
            String cleaned = json.replaceAll("```json|```", "").trim();
            return objectMapper.readValue(cleaned, type);
        } catch (Exception e) {
            log.error("Failed to parse Gemini response: {}", e.getMessage());
            throw new RuntimeException("Failed to parse AI response");
        }
    }
}
