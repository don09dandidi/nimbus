# ---------- stage 1: build frontend (React/Vite) ----------
FROM node:22-alpine AS frontend-build
WORKDIR /app/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# ---------- stage 2: build backend (Java/Maven) + teste unitare ----------
FROM maven:3.9-eclipse-temurin-17 AS backend-build
WORKDIR /app/backend
COPY backend/pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY backend/src ./src
RUN mvn -B clean package

# ---------- stage 3: runtime (JRE, utilizator neprivilegiat) ----------
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

RUN addgroup -S -g 1000 app && adduser -S -u 1000 -G app app \
    && mkdir -p /app/data && chown app:app /app/data

COPY --from=backend-build /app/backend/target/cloudestorage.jar ./cloudestorage.jar
COPY --from=frontend-build /app/frontend/dist ./public

# date persistente (SQLite, cheia AES, fișierele criptate, security.log) — volum în K8s
VOLUME ["/app/data"]

ENV PORT=7070 \
    DATA_DIR=/app/data \
    COOKIE_SECURE=true
EXPOSE 7070
USER app

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "cloudestorage.jar"]
