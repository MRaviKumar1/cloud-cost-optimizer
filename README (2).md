# ☁️ Cloud Cost Optimizer AI

> An **AWS Cost Explorer–style** AI-powered platform built with **Java 17 + Spring Boot 3** microservices.
> Detects cost anomalies, forecasts spending, and generates savings recommendations using OpenAI / Google Gemini.

[![Java](https://img.shields.io/badge/Java-17-orange.svg)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2-green.svg)](https://spring.io/projects/spring-boot)
[![Kafka](https://img.shields.io/badge/Apache%20Kafka-3.6-black.svg)](https://kafka.apache.org/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-15-blue.svg)](https://www.postgresql.org/)
[![Redis](https://img.shields.io/badge/Redis-7-red.svg)](https://redis.io/)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

---

## 🎯 What This Project Does

| Feature | Description |
|---------|-------------|
| 📊 **Multi-Cloud Ingestion** | Pulls billing data from AWS, GCP & Azure via Kafka |
| 🤖 **AI Anomaly Detection** | OpenAI/Gemini detects cost spikes with root-cause explanation |
| 📈 **Spend Forecasting** | AI predicts 30/60/90-day cloud costs |
| 💡 **Recommendations** | Right-sizing, reserved instances, spot fleet suggestions |
| 🔔 **Budget Alerts** | Redis-backed threshold engine → Email + Slack notifications |
| 📋 **Automated Reports** | Scheduled AI-written PDF cost reports |
| 🔐 **Multi-Tenant Auth** | JWT + OAuth2, org-scoped data isolation |

---

## 🏗️ Architecture

```
Client → API Gateway (:8080) → [JWT Filter + Rate Limiting + Service Discovery]
              │
    ┌─────────┼──────────────┐
    ▼         ▼              ▼
Auth       Analysis      Ingestion
:8081       :8083          :8082
    │         │              │
    └─────────┴──────────────┘
              │
    ┌─────────┼──────────────┐
    ▼         ▼              ▼
PostgreSQL  Redis          Kafka
TimescaleDB Cache+Alerts  billing-events
```

---

## 🛠️ Tech Stack

| Layer | Technology |
|-------|-----------|
| Language | Java 17 |
| Framework | Spring Boot 3.2 + Spring Cloud |
| AI / LLM | OpenAI GPT-4o-mini **or** Google Gemini 1.5 Flash |
| Messaging | Apache Kafka (billing event streaming) |
| Database | PostgreSQL 15 + TimescaleDB (time-series) |
| Cache | Redis 7 (caching + budget alerts) |
| Auth | Spring Security + JWT + OAuth2 |
| Testing | JUnit 5 + Mockito + Testcontainers |
| CI/CD | GitHub Actions → Docker → AWS EC2 |
| Monitoring | Micrometer + Prometheus + Grafana |

---

## 🚀 Quick Start

### Prerequisites
- Java 17+
- Docker Desktop
- Maven 3.9+

### 1. Clone and configure

```bash
git clone https://github.com/YOUR_USERNAME/cloud-cost-optimizer.git
cd cloud-cost-optimizer
cp .env.example .env
# Edit .env → add your AI_API_KEY
```

### 2. Start infrastructure

```bash
docker compose up -d postgres redis zookeeper kafka
docker compose ps  # verify all 4 are healthy
```

### 3. Build all services

```bash
cd eureka-server     && mvn clean package -DskipTests && cd ..
cd auth-service      && mvn clean package -DskipTests && cd ..
cd ingestion-service && mvn clean package -DskipTests && cd ..
cd analysis-service  && mvn clean package -DskipTests && cd ..
cd alert-service     && mvn clean package -DskipTests && cd ..
cd report-service    && mvn clean package -DskipTests && cd ..
cd api-gateway       && mvn clean package -DskipTests && cd ..
```

### 4. Start services (7 terminal windows)

```bash
# Window 1
cd eureka-server && java -jar target/eureka-server-1.0.0.jar

# Window 2
cd auth-service && java -jar target/auth-service-1.0.0.jar

# Window 3
cd api-gateway && java -jar target/api-gateway-1.0.0.jar

# Windows 4-7: ingestion-service, analysis-service, alert-service, report-service
```

### 5. Test it works!

```bash
# Register
curl -X POST http://localhost:8081/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"orgName":"My Company","fullName":"John","email":"john@test.com","password":"Pass@1234"}'

# Login
curl -X POST http://localhost:8081/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"john@test.com","password":"Pass@1234"}'
```

---

## 📁 Project Structure

```
cloud-cost-optimizer/
├── api-gateway/          ← Spring Cloud Gateway, JWT filter, rate limiting
├── auth-service/         ← JWT + OAuth2 auth, multi-tenant users
├── ingestion-service/    ← Kafka producer, mock AWS/GCP/Azure billing
├── analysis-service/     ← AI engine, anomaly detection, recommendations
├── alert-service/        ← Budget rules, email + Slack alerts
├── report-service/       ← PDF generation, AI summaries
├── eureka-server/        ← Service discovery registry
├── docker-compose.yml    ← Full stack one-command startup
├── init-db.sql           ← PostgreSQL + TimescaleDB schema
└── .github/workflows/    ← GitHub Actions CI/CD pipeline
```

---

## 🌐 Service URLs

| Service | URL |
|---------|-----|
| API Gateway | http://localhost:8080 |
| Eureka Dashboard | http://localhost:8761 |
| Swagger UI | http://localhost:8081/swagger-ui.html |
| Grafana | http://localhost:3000 (admin/admin) |
| Prometheus | http://localhost:9090 |

---

## 🔑 Switching AI Providers

In `.env`:
```bash
# OpenAI (default)
AI_PROVIDER=openai
AI_API_KEY=sk-...

# Google Gemini (free tier)
AI_PROVIDER=gemini
AI_API_KEY=AIza...
```

---

## 💡 Key Design Decisions

**Why Kafka over REST between services?**
Billing ingestion is bursty. Kafka decouples ingestion rate from analysis capacity and provides event replay if the AI service goes down.

**Why TimescaleDB over plain PostgreSQL?**
Cloud cost data is fundamentally time-series. Hypertables auto-partition by time and continuous aggregates pre-compute daily rollups — 10-100x faster on time-range queries.

**Why Redis for budget alerts?**
Budget thresholds need sub-millisecond reads on every billing event. Redis reads in <1ms vs 10-50ms for PostgreSQL under load.

---

## 🧪 Running Tests

```bash
cd auth-service
mvn test              # unit tests
mvn verify            # unit + integration (needs Docker)
```

---

## 📄 License

MIT License — see [LICENSE](LICENSE) for details.
