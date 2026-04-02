package com.costoptimizer.alert;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.*;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

// ─── Main Application ─────────────────────────────────────────

@SpringBootApplication
@EnableDiscoveryClient
@EnableScheduling
public class AlertServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(AlertServiceApplication.class, args);
    }

    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }
}

// ─── Budget Alert Service ──────────────────────────────────────

@Service
@RequiredArgsConstructor
@Slf4j
class BudgetAlertService {

    private final RedisTemplate<String, String> redisTemplate;
    private final EmailAlertService emailService;
    private final SlackAlertService slackService;

    private static final String BUDGET_KEY_PREFIX = "budget:";
    private static final String ALERT_COOLDOWN_PREFIX = "alert-cooldown:";

    /**
     * Set a budget limit for an org in Redis (fast reads on every billing event)
     */
    public void setBudgetRule(String orgId, String ruleId, double monthlyLimit,
                               int alertAtPct, String email, String slackWebhook) {
        String key = BUDGET_KEY_PREFIX + orgId + ":" + ruleId;
        Map<String, String> rule = Map.of(
            "monthlyLimit",  String.valueOf(monthlyLimit),
            "alertAtPct",    String.valueOf(alertAtPct),
            "email",         email != null ? email : "",
            "slackWebhook",  slackWebhook != null ? slackWebhook : ""
        );
        redisTemplate.opsForHash().putAll(key, rule);
        // Budget rules don't expire
        log.info("Budget rule set: org={} limit=${} alertAt={}%", orgId, monthlyLimit, alertAtPct);
    }

    /**
     * Called by Kafka consumer on every billing event.
     * Checks all budget rules for the org and fires alerts if needed.
     */
    public void checkBudgets(String orgId, BigDecimal currentMonthSpend) {
        String pattern = BUDGET_KEY_PREFIX + orgId + ":*";
        var keys = redisTemplate.keys(pattern);
        if (keys == null || keys.isEmpty()) return;

        for (String key : keys) {
            Map<Object, Object> rule = redisTemplate.opsForHash().entries(key);
            if (rule.isEmpty()) continue;

            double limit = Double.parseDouble((String) rule.get("monthlyLimit"));
            int pct = Integer.parseInt((String) rule.getOrDefault("alertAtPct", "90"));
            double threshold = limit * (pct / 100.0);

            if (currentMonthSpend.doubleValue() >= threshold) {
                String cooldownKey = ALERT_COOLDOWN_PREFIX + key;
                // Only alert once per 24h per rule (avoid spam)
                if (Boolean.FALSE.equals(redisTemplate.hasKey(cooldownKey))) {
                    double usedPct = (currentMonthSpend.doubleValue() / limit) * 100;
                    String message = String.format(
                        "⚠️ Budget Alert: You've used %.1f%% ($%.2f of $%.2f budget)",
                        usedPct, currentMonthSpend.doubleValue(), limit);

                    String email = (String) rule.get("email");
                    String webhook = (String) rule.get("slackWebhook");

                    if (email != null && !email.isBlank()) {
                        emailService.sendAlert(email, "Cloud Cost Budget Alert", message);
                    }
                    if (webhook != null && !webhook.isBlank()) {
                        slackService.sendAlert(webhook, message);
                    }

                    // Set 24h cooldown
                    redisTemplate.opsForValue().set(cooldownKey, "1", Duration.ofHours(24));
                    log.warn("Budget alert fired: org={} spend=${} limit=${}",
                        orgId, currentMonthSpend, limit);
                }
            }
        }
    }

    public void deleteBudgetRule(String orgId, String ruleId) {
        redisTemplate.delete(BUDGET_KEY_PREFIX + orgId + ":" + ruleId);
    }
}

// ─── Email Alert Service ──────────────────────────────────────

@Service
@RequiredArgsConstructor
@Slf4j
class EmailAlertService {

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:noreply@costoptimizer.com}")
    private String fromEmail;

    public void sendAlert(String to, String subject, String body) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromEmail);
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
            log.info("Alert email sent to: {}", to);
        } catch (Exception e) {
            log.error("Failed to send email to {}: {}", to, e.getMessage());
        }
    }
}

// ─── Slack Alert Service ──────────────────────────────────────

@Service
@RequiredArgsConstructor
@Slf4j
class SlackAlertService {

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public void sendAlert(String webhookUrl, String message) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            Map<String, String> body = Map.of(
                "text", message,
                "username", "Cloud Cost Optimizer",
                "icon_emoji", ":money_with_wings:"
            );
            HttpEntity<Map<String, String>> request = new HttpEntity<>(body, headers);
            restTemplate.postForObject(webhookUrl, request, String.class);
            log.info("Slack alert sent to webhook");
        } catch (Exception e) {
            log.error("Failed to send Slack alert: {}", e.getMessage());
        }
    }
}

// ─── Kafka Consumer for Cost Events ──────────────────────────

@Component
@RequiredArgsConstructor
@Slf4j
class AlertKafkaConsumer {

    private final BudgetAlertService alertService;
    private final ObjectMapper objectMapper;
    private final RedisTemplate<String, String> redisTemplate;

    private static final String MONTHLY_SPEND_KEY = "monthly-spend:";

    @KafkaListener(topics = "billing-events", groupId = "alert-service")
    public void onBillingEvent(String message) {
        try {
            Map<String, Object> event = objectMapper.readValue(message, Map.class);
            String orgId = (String) event.get("orgId");
            BigDecimal amount = new BigDecimal(event.get("amount").toString());

            // Accumulate monthly spend in Redis (TTL = 35 days)
            String key = MONTHLY_SPEND_KEY + orgId;
            redisTemplate.opsForValue().increment(key,
                (long)(amount.doubleValue() * 10000)); // store as cents * 100
            redisTemplate.expire(key, 35, TimeUnit.DAYS);

            // Get current total
            String totalStr = redisTemplate.opsForValue().get(key);
            BigDecimal currentTotal = totalStr != null
                ? new BigDecimal(totalStr).divide(BigDecimal.valueOf(10000))
                : amount;

            alertService.checkBudgets(orgId, currentTotal);
        } catch (Exception e) {
            log.error("Error processing billing event for alerts: {}", e.getMessage());
        }
    }
}

// ─── Alert REST Controller ────────────────────────────────────

@RestController
@RequestMapping("/api/v1/alerts")
@RequiredArgsConstructor
class AlertController {

    private final BudgetAlertService alertService;

    record BudgetRuleRequest(double monthlyLimit, int alertAtPct,
                              String email, String slackWebhook) {}

    @PostMapping("/budgets/{orgId}")
    public ResponseEntity<Map<String, String>> createBudget(
            @PathVariable String orgId,
            @RequestBody BudgetRuleRequest req) {
        String ruleId = UUID.randomUUID().toString();
        alertService.setBudgetRule(orgId, ruleId,
            req.monthlyLimit(), req.alertAtPct(), req.email(), req.slackWebhook());
        return ResponseEntity.ok(Map.of("ruleId", ruleId, "status", "created"));
    }

    @DeleteMapping("/budgets/{orgId}/{ruleId}")
    public ResponseEntity<Void> deleteBudget(
            @PathVariable String orgId, @PathVariable String ruleId) {
        alertService.deleteBudgetRule(orgId, ruleId);
        return ResponseEntity.noContent().build();
    }
}
