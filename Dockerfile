# Imagem única: frontend compilado embutido no backend.
FROM node:24-alpine AS frontend
WORKDIR /app
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-fund --no-audit
COPY frontend/ ./
RUN npm run build

FROM eclipse-temurin:21-jdk AS backend
WORKDIR /app
COPY backend/.mvn .mvn
COPY backend/mvnw backend/pom.xml ./
RUN sh ./mvnw -q -B dependency:go-offline
COPY backend/src src
COPY --from=frontend /app/dist src/main/resources/static
# Os testes exigem MySQL e rodam antes da publicação (ver docs/IMPLANTACAO.md).
RUN sh ./mvnw -q -B package -DskipTests

FROM eclipse-temurin:21-jre AS app
RUN useradd --system --uid 10001 loja && mkdir -p /dados/uploads /dados/backup && chown -R loja /dados
COPY --from=backend /app/target/loja-roupas.jar /app/loja-roupas.jar
USER loja
ENV SPRING_PROFILES_ACTIVE=prod SERVER_ADDRESS=0.0.0.0 UPLOADS_DIR=/dados/uploads TZ=America/Sao_Paulo
VOLUME /dados/uploads
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 CMD curl -fsS http://localhost:8080/api/saude || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-Djava.awt.headless=true", "-jar", "/app/loja-roupas.jar"]

# Serviço de backup: mesma aplicação (ferramenta de linha de comando) + cliente MySQL + rclone.
FROM eclipse-temurin:21-jre AS backup
RUN apt-get update && apt-get install -y --no-install-recommends mysql-client rclone ca-certificates tzdata \
    && rm -rf /var/lib/apt/lists/* && useradd --system --uid 10002 backup && mkdir -p /dados/backup && chown -R backup /dados/backup
COPY --from=backend /app/target/loja-roupas.jar /app/loja-roupas.jar
USER backup
ENV TZ=America/Sao_Paulo
ENTRYPOINT ["java", "-Dloader.main=br.com.lojaderoupas.backup.FerramentaBackup", "-cp", "/app/loja-roupas.jar", "org.springframework.boot.loader.launch.PropertiesLauncher"]
CMD ["agendador"]
