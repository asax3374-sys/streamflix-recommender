# StreamFlix container for Render
FROM eclipse-temurin:17-jdk AS build
WORKDIR /build
COPY src/ ./src/
RUN mkdir -p out && javac --release 8 -encoding UTF-8 -d out src/streamflix/*.java

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/out ./out
COPY public/ ./public/
RUN mkdir -p /app/data
ENV PORT=10000
EXPOSE 10000
CMD ["sh", "-c", "exec java -Dstreamflix.port=${PORT:-10000} -cp out streamflix.Main"]
