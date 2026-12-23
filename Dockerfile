# Stage 1: Build executable JAR
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /workspace
COPY mvnw mvnw.cmd pom.xml ./
COPY .mvn .mvn
COPY calensync-domain/pom.xml calensync-domain/
COPY calensync-application/pom.xml calensync-application/
COPY calensync-ingestion/pom.xml calensync-ingestion/
COPY calensync-read-api/pom.xml calensync-read-api/
COPY calensync-mcp-gateway/pom.xml calensync-mcp-gateway/
COPY calensync-infrastructure/pom.xml calensync-infrastructure/
COPY calensync-app/pom.xml calensync-app/
RUN ./mvnw -B -q dependency:go-offline
COPY . .
RUN ./mvnw -B -DskipTests package

# Stage 2: Minimal non-root runtime image
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S calensync && adduser -S calensync -G calensync
COPY --from=build /workspace/calensync-app/target/calensync-app-0.1.0-SNAPSHOT.jar app.jar
USER calensync
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
