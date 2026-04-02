# ☁️ Cloud Cost Optimizer AI

> An AWS Cost Explorer–style platform built with **Java 17 + Spring Boot 3** microservices,
> powered by AI (OpenAI / Google Gemini) for anomaly detection, spend forecasting, and
> automated cost-saving recommendations.

[![CI/CD](https://github.com/yourusername/cloud-cost-optimizer/actions/workflows/ci-cd.yml/badge.svg)](https://github.com/yourusername/cloud-cost-optimizer/actions)
[![Java](https://img.shields.io/badge/Java-17-orange.svg)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2-green.svg)](https://spring.io/projects/spring-boot)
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
                        ┌─────────────────────────────┐
  Client (React / CLI)  │       API Gateway :8080      │  ← JWT auth filter
                        │   Spring Cloud Gateway        │  ← Rate limiting (Redis)
                        │   Route → lb://service-name  │  ← Service discovery
                        └──────────┬──────────────────-┘
                                   │
              ┌────────────────────┼────────────────────┐
              ▼                    ▼                     ▼
     ┌─────────────────┐  ┌──────────────────┐  ┌──────────────────┐
     │  Auth Service   │  │ Analysis Service  │  │ Ingestion Service│
     │     :8081       │  │      :8083        │  │     :8082        │
     │  JWT + BCrypt   │  │  AI + Kafka Cons. │  │  Kafka Producer  │
     └────────┬────────┘  └────────┬──────────┘  └────────┬─────────┘
              │                    │                       │
              └────────────────────▼───────────────────────┘
                                   │
              ┌────────────────────┼────────────────────┐
              ▼                    ▼                     ▼
     ┌─────────────┐      ┌──────────────┐     ┌──────────────────┐
     │  PostgreSQL  │      │    Redis      │     │     Kafka        │
     │ TimescaleDB  │      │  Cache+Alerts │     │ billing-events   │
     └─────────────┘      └──────────────┘     └──────────────────┘
```

---

## 🛠️ Tech Stack

| Layer | Technology |
|-------|-----------|
| Language | Java 17 (Records, Sealed Classes, Pattern Matching) |
| Framework | Spring Boot 3.2 |
| Microservices | Spring Cloud Gateway, Eureka, Config Server |
| AI / LLM | OpenAI GPT-4o-mini **or** Google Gemini 1.5 Flash |
| Messaging | Apache Kafka (billing event streaming) |
| Database | PostgreSQL 15 + TimescaleDB (time-series hypertables) |
| Cache | Redis 7 (caching, rate limiting, budget thresholds) |
| Auth | Spring Security + JWT + OAuth2 |
| Docs | Springdoc OpenAPI 3 (Swagger UI) |
| Testing | JUnit 5 + Mockito + **Testcontainers** (real DB in CI) |
| CI/CD | GitHub Actions → Docker → AWS EC2 |
| Monitoring | Micrometer + Prometheus + Grafana |

---

## 🚀 Quick Start (5 minutes)

### Prerequisites
- Java 17+
- Docker Desktop
- Maven 3.9+

### 1. Clone the repo
```bash
git clone https://github.com/yourusername/cloud-cost-optimizer.git
cd cloud-cost-optimizer
```

### 2. Set up environment variables
```bash
cp .env.example .env
# Edit .env and add your AI API key:
# AI_API_KEY=sk-your-openai-key   (or Gemini key)
# AI_PROVIDER=openai               (or gemini)
```

### 3. Start all infrastructure + services
```bash
docker compose up -d
```

This starts: PostgreSQL, Redis, Kafka, Eureka, API Gateway, and all 5 microservices.

### 4. Verify everything is running
```bash
# Check all containers
docker compose ps

# Check API Gateway health
curl http://localhost:8080/actuator/health

# View Eureka dashboard (all registered services)
open http://localhost:8761

# View Swagger API docs
open http://localhost:8081/swagger-ui.html
```

### 5. Register and start using the API
```bash
# Register your org
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{
    "orgName": "My Company",
    "fullName": "Your Name",
    "email": "you@company.com",
    "password": "SecurePass@123"
  }'

# Login → get JWT token
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email": "you@company.com", "password": "SecurePass@123"}'

# Run AI analysis (use token from login response)
curl -X POST http://localhost:8080/api/v1/analysis/run \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"

# Get dashboard summary
curl http://localhost:8080/api/v1/dashboard \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"

# Get AI recommendations
curl http://localhost:8080/api/v1/recommendations \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

---

## 📁 Project Structure

```
cloud-cost-optimizer/
├── api-gateway/              ← Spring Cloud Gateway, JWT filter, rate limiting
├── auth-service/             ← JWT + OAuth2 auth, multi-tenant users
├── ingestion-service/        ← Kafka producer, mock AWS/GCP/Azure billing
├── analysis-service/         ← AI engine, anomaly detection, recommendations
├── alert-service/            ← Budget rules, email + Slack alerts
├── report-service/           ← Scheduled PDF report generation
├── eureka-server/            ← Service discovery registry
├── monitoring/
│   └── prometheus.yml        ← Prometheus scrape config
├── .github/workflows/
│   └── ci-cd.yml             ← GitHub Actions CI/CD pipeline
├── init-db.sql               ← Full DB schema with TimescaleDB
├── docker-compose.yml        ← Full stack: infra + all services
└── .env.example              ← Environment variables template
```

---

## 🧪 Running Tests

```bash
# Run unit + integration tests for auth-service
cd auth-service
mvn clean verify

# Run all services (Testcontainers pulls real Docker images automatically)
for svc in auth-service analysis-service ingestion-service; do
  echo "Testing $svc..."
  cd $svc && mvn clean verify && cd ..
done
```

Tests use **Testcontainers** — real PostgreSQL and Kafka containers spin up in CI, no mocks.

---

## 🌐 API Endpoints

All endpoints are available through the API Gateway at `http://localhost:8080`.

| Method | Path | Description |
|--------|------|-------------|
| POST | `/api/v1/auth/register` | Register new org + admin |
| POST | `/api/v1/auth/login` | Login → JWT tokens |
| POST | `/api/v1/auth/refresh` | Refresh access token |
| GET | `/api/v1/dashboard` | Dashboard summary |
| POST | `/api/v1/analysis/run` | Trigger AI analysis |
| GET | `/api/v1/anomalies` | List detected anomalies |
| POST | `/api/v1/anomalies/{id}/resolve` | Resolve anomaly |
| GET | `/api/v1/recommendations` | AI recommendations |
| POST | `/api/v1/recommendations/{id}/apply` | Apply recommendation |
| GET | `/api/v1/forecast?days=30` | Spend forecast |
| POST | `/api/v1/alerts/budgets/{orgId}` | Create budget alert |
| POST | `/api/v1/ingestion/trigger/{orgId}` | Trigger billing ingest |

Full interactive docs: **http://localhost:8081/swagger-ui.html**

---

## 📊 Monitoring

| Service | URL |
|---------|-----|
| Eureka Dashboard | http://localhost:8761 |
| Prometheus | http://localhost:9090 |
| Grafana | http://localhost:3000 (admin/admin) |
| Swagger UI | http://localhost:8081/swagger-ui.html |

---

## 🔑 Switching AI Providers

In `.env`:
```bash
# Use OpenAI (default)
AI_PROVIDER=openai
AI_API_KEY=sk-...

# Or switch to Google Gemini (free tier available)
AI_PROVIDER=gemini
AI_API_KEY=AIza...
```

Restart analysis-service: `docker compose restart analysis-service`

---

## 💡 Key Design Decisions

**Why Kafka over direct REST between services?**
Billing ingestion is bursty. Kafka decouples ingestion rate from analysis capacity and provides event replay if the AI service goes down.

**Why TimescaleDB over plain PostgreSQL?**
Cloud cost data is fundamentally time-series. Hypertables auto-partition by time and continuous aggregates pre-compute daily rollups — 10-100x faster on time-range queries.

**Why Redis for budget alerts?**
Budget thresholds need sub-millisecond reads on every billing event. Redis reads in <1ms vs 10-50ms for PostgreSQL under load.

**Why multi-tenant data isolation via org_id?**
Every JPA query is scoped to org_id extracted from JWT — no org can ever access another org's data, even with bugs.

---

## 📄 License

MIT License — see [LICENSE](LICENSE) for details.
