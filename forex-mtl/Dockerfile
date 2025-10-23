FROM hseeberger/scala-sbt:17.0.2_1.6.2_3.1.1 AS builder

WORKDIR /app

# Копируем sbt-конфиги отдельно, чтобы кэшировать зависимости
COPY . .

# Скачиваем зависимости (это ускоряет последующие билды)
RUN sbt update

# Копируем остальной проект

# Собираем fat-jar с помощью sbt-assembly
RUN sbt clean assembly


# ==== Stage 2: run ====
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

# Копируем собранный jar из builder stage
COPY --from=builder /app/target/scala-*/forex-assembly*.jar app.jar

EXPOSE 8081

# Запуск приложения
ENTRYPOINT ["java", "-jar", "app.jar"]