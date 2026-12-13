FROM node:22-alpine AS ui
WORKDIR /ui
COPY frontend/ .
RUN npm install && npm run build
FROM gradle:8.10.2-jdk17 AS build
WORKDIR /app
COPY . .
COPY --from=ui /ui/dist/cairn/browser/ src/main/resources/static/
RUN gradle installDist --no-daemon
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/build/install/ /app/dist/
RUN mkdir /data
EXPOSE 8080
CMD ["sh","-c","exec /app/dist/*/bin/$(ls /app/dist | head -1)"]
