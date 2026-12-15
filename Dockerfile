# syntax=docker/dockerfile:1
FROM node:26.15.0-bookworm-slim AS frontend
WORKDIR /build/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM eclipse-temurin:27.0.1.1_4-jdk-alpine AS java-toolchain
# Maven et le JDK suivent backend/.tool-versions et backend/.java-version.
# La somme publiée par Apache protège la distribution utilisée pour ce couple.
ADD https://archive.apache.org/dist/maven/maven-3/3.10.3/binaries/apache-maven-3.10.3-bin.tar.gz /tmp/maven.tar.gz
WORKDIR /build/backend
RUN printf '%s  /tmp/maven.tar.gz\n' '7d3df2acfb4fd2a6e0e2bd19509e336484cc7c205e6c26bdba4cf5656a6513ee64d97e8de0350eb484b8e905c9b4b0058b9a14086293fed788599b593a3c16ff' | sha512sum -c - && tar -xzf /tmp/maven.tar.gz -C /opt && rm /tmp/maven.tar.gz
FROM java-toolchain AS backend
COPY backend/pom.xml ./pom.xml
COPY backend/src/ ./src/
# Le JAR sert aussi Angular afin de conserver une origine et une session uniques.
COPY --from=frontend /build/frontend/dist/frontend/browser/ ./src/main/resources/static/
RUN --mount=type=cache,target=/root/.m2 /opt/apache-maven-3.10.3/bin/mvn --batch-mode --no-transfer-progress package

FROM eclipse-temurin:27.0.1.1_4-jre-alpine
WORKDIR /app
COPY --from=backend /build/backend/target/*.jar ./audit.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/audit.jar"]
