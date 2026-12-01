FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B -DskipTests package
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 --create-home app && mkdir /app/var && chown -R app:app /app
COPY --from=build --chown=app:app /build/target/releasedock-1.0.0.jar /app/app.jar
USER app
ENV PORT=8094
EXPOSE 8094
ENTRYPOINT ["java","-jar","/app/app.jar"]
