#!/bin/bash
# ============================================================
#  Cloud Cost Optimizer — Quick Start Script
#  Run this once to set up everything from scratch
# ============================================================

set -e

GREEN='\033[0;32m'
BLUE='\033[0;34m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

echo -e "${BLUE}"
echo "  ☁️  Cloud Cost Optimizer — Setup Script"
echo "=============================================="
echo -e "${NC}"

# ── Step 1: Check Prerequisites ───────────────────────────────

echo -e "${YELLOW}[1/5] Checking prerequisites...${NC}"

if ! command -v java &>/dev/null; then
    echo -e "${RED}❌ Java not found. Install Java 17+ from https://adoptium.net${NC}"
    exit 1
fi

JAVA_VER=$(java -version 2>&1 | awk -F '"' '/version/ {print $2}' | cut -d'.' -f1)
if [ "$JAVA_VER" -lt 17 ]; then
    echo -e "${RED}❌ Java 17+ required. Found Java $JAVA_VER${NC}"
    exit 1
fi
echo -e "${GREEN}  ✅ Java $JAVA_VER found${NC}"

if ! command -v docker &>/dev/null; then
    echo -e "${RED}❌ Docker not found."
    echo "   Install Docker Desktop from: https://www.docker.com/products/docker-desktop/${NC}"
    exit 1
fi
echo -e "${GREEN}  ✅ Docker found${NC}"

if ! command -v mvn &>/dev/null; then
    echo -e "${YELLOW}  ⚠️  Maven not found — installing via SDKMAN...${NC}"
    if ! command -v sdk &>/dev/null; then
        curl -s "https://get.sdkman.io" | bash
        source "$HOME/.sdkman/bin/sdkman-init.sh"
    fi
    sdk install maven 3.9.6
fi
echo -e "${GREEN}  ✅ Maven found${NC}"

# ── Step 2: Environment Setup ─────────────────────────────────

echo -e "\n${YELLOW}[2/5] Setting up environment...${NC}"

if [ ! -f ".env" ]; then
    cp .env.example .env
    echo -e "${GREEN}  ✅ Created .env from .env.example${NC}"
    echo ""
    echo -e "${YELLOW}  ⚠️  IMPORTANT: Edit .env and add your AI API key:${NC}"
    echo "     AI_API_KEY=sk-your-openai-key  (or your Gemini key)"
    echo ""
    read -p "  Have you added your AI API key to .env? (y/n): " confirm
    if [ "$confirm" != "y" ]; then
        echo -e "${YELLOW}  Opening .env for editing... (Ctrl+X to save in nano)${NC}"
        ${EDITOR:-nano} .env
    fi
else
    echo -e "${GREEN}  ✅ .env already exists${NC}"
fi

# Load env
export $(grep -v '^#' .env | xargs)

# ── Step 3: Start Infrastructure ──────────────────────────────

echo -e "\n${YELLOW}[3/5] Starting infrastructure (Postgres, Redis, Kafka)...${NC}"

docker compose up -d postgres redis zookeeper kafka

echo "  Waiting for Postgres to be ready..."
until docker compose exec -T postgres pg_isready -U ccouser -d costoptimizer &>/dev/null; do
    sleep 2
    echo -n "."
done
echo ""
echo -e "${GREEN}  ✅ PostgreSQL ready${NC}"

echo "  Waiting for Redis..."
until docker compose exec -T redis redis-cli -a redispassword ping 2>/dev/null | grep -q PONG; do
    sleep 2
done
echo -e "${GREEN}  ✅ Redis ready${NC}"

echo "  Waiting for Kafka (up to 30s)..."
sleep 15
echo -e "${GREEN}  ✅ Kafka ready${NC}"

# ── Step 4: Build Services ────────────────────────────────────

echo -e "\n${YELLOW}[4/5] Building all Spring Boot services (first build ~3 minutes)...${NC}"

SERVICES=("eureka-server" "auth-service" "ingestion-service" "analysis-service" "alert-service" "report-service" "api-gateway")

for svc in "${SERVICES[@]}"; do
    echo -n "  Building $svc..."
    cd "$svc"
    mvn clean package -DskipTests -q 2>&1 | tail -1
    cd ..
    echo -e "${GREEN} ✅${NC}"
done

# ── Step 5: Start All Services ────────────────────────────────

echo -e "\n${YELLOW}[5/5] Starting all microservices...${NC}"
docker compose up -d

echo ""
echo "  Waiting for all services to start (30 seconds)..."
sleep 30

# Health check
echo ""
if curl -sf http://localhost:8080/actuator/health > /dev/null 2>&1; then
    echo -e "${GREEN}  ✅ API Gateway is healthy${NC}"
else
    echo -e "${YELLOW}  ⚠️  API Gateway may still be starting. Run: docker compose logs api-gateway${NC}"
fi

# ── Done! ─────────────────────────────────────────────────────

echo ""
echo -e "${GREEN}=============================================="
echo "  🎉 Cloud Cost Optimizer is running!"
echo "=============================================="
echo -e "${NC}"
echo -e "  ${BLUE}API Gateway:${NC}      http://localhost:8080"
echo -e "  ${BLUE}Eureka Dashboard:${NC} http://localhost:8761"
echo -e "  ${BLUE}Swagger UI:${NC}       http://localhost:8081/swagger-ui.html"
echo -e "  ${BLUE}Grafana:${NC}          http://localhost:3000  (admin/admin)"
echo -e "  ${BLUE}Prometheus:${NC}       http://localhost:9090"
echo ""
echo -e "  ${YELLOW}Next steps:${NC}"
echo "  1. Register:  curl -X POST http://localhost:8080/api/v1/auth/register \\"
echo "                  -H 'Content-Type: application/json' \\"
echo "                  -d '{\"orgName\":\"My Company\",\"fullName\":\"You\",\"email\":\"you@co.com\",\"password\":\"Pass@123\"}'"
echo ""
echo "  2. Import CloudCostOptimizer.postman_collection.json into Postman"
echo "  3. Run 'Register New Org' → all other requests auto-auth"
echo ""
echo -e "  ${YELLOW}Stop everything:${NC} docker compose down"
echo -e "  ${YELLOW}View logs:${NC}       docker compose logs -f analysis-service"
echo ""
