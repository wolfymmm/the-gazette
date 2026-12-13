# Збірка та запуск сервера The Gazette у контейнері.
# Збирати з КОРЕНЯ проєкту (потрібен gradle wrapper):
#   docker build -f server/Dockerfile -t gazette-server .
#   docker run -p 8095:8095 -v gazette-data:/data gazette-server

FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY gradlew ./
COPY gradle/wrapper gradle/wrapper
COPY server server
RUN chmod +x gradlew && ./gradlew -p server installDist --no-daemon

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/server/build/install/server /app
ENV PORT=8095 \
    DB_PATH=/data/gazette.db \
    CACHE_TTL_MINUTES=10
VOLUME /data
EXPOSE 8095
CMD ["/app/bin/server"]
