# ---- Build stage ----
FROM gradle:8.14.3-jdk21 AS build
WORKDIR /app
COPY . .
RUN chmod +x ./gradlew && ./gradlew clean bootJar

# ---- Run stage ----
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/build/libs/one-to-one.jar app.jar

# Render deployments should use production profile by default.
ENV SPRING_PROFILES_ACTIVE=render

EXPOSE 8080
# Both Render instances have 512 MiB. Leave room for class metadata, native
# buffers and request threads alongside the bounded heap. Keep Java as PID 1.
ENTRYPOINT ["java", "-XX:ActiveProcessorCount=1", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-Xms48m", "-Xmx160m", "-Xss512k", "-XX:ReservedCodeCacheSize=48m", "-XX:MaxDirectMemorySize=32m", "-jar", "app.jar"]
