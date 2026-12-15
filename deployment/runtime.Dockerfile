# L'archive contient déjà Spring Boot et Angular. Le même JRE et le même UID
# que l'image de recette les exécutent sans installer Maven, un JDK ni Node.js.
FROM eclipse-temurin:27.0.1.1_4-jre-alpine
WORKDIR /app
COPY audit.jar ./audit.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/audit.jar"]
