# Etapa 1: compila el jar (los tests corren en GitHub Actions, no aquí).
FROM eclipse-temurin:25-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY src src
RUN ./mvnw -B -q package -DskipTests && mv target/backend-*.jar target/app.jar

# Etapa 2: imagen liviana que solo ejecuta el jar, sin root.
FROM eclipse-temurin:25-jre
WORKDIR /app
RUN useradd --system --no-create-home appuser
COPY --from=build /app/target/app.jar app.jar
USER appuser
# Sin perfil, la configuración es la de producción; se deja explícito por claridad.
ENV SPRING_PROFILES_ACTIVE=prd
# Railway define PORT; en local se usa 8080.
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=75 -Dserver.port=${PORT:-8080} -jar app.jar"]
