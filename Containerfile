# =====================================================================
#  Caso 2 - PragmaTalk - IMAGEN DELIBERADAMENTE VULNERABLE (Log4Shell)
#  Solo para la demo educativa. NO publicar esta imagen en ningún lado.
#  Construir:  podman build -t caso2-log4shell -f Containerfile .
# =====================================================================

# ---- Etapa 1: compilar el jar ejecutable (con log4j 2.14.1 dentro) ----
FROM docker.io/library/maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
# Opcional: --build-arg MVN_ARGS=-Pcorregido construye la versión corregida
ARG MVN_ARGS=""
# El pom primero, para cachear la descarga de dependencias
COPY pom.xml .
RUN mvn -q -DskipTests $MVN_ARGS dependency:go-offline || true
COPY src ./src
RUN mvn -q -DskipTests $MVN_ARGS package

# ---- Etapa 2: imagen de ejecución, solo el JRE ----
FROM docker.io/library/eclipse-temurin:17-jre-jammy
WORKDIR /app

# Un "secreto" de mentira para la demo de exfiltración (ver README).
# En una app real, aquí vivirían credenciales, tokens, variables del entorno.
ENV FLAG="pragma-secreto-ROBADO-por-log4shell"

# Dentro del contenedor hay que escuchar en todas las interfaces
# para poder publicar el puerto hacia el host.
ENV BIND_ADDR=0.0.0.0
ENV PORT=8083

# Jar fino + sus dependencias en lib/ (ver pom.xml: NO usamos uber-jar para no
# romper el registro de plugins de log4j). El manifest apunta a lib/ con Class-Path.
COPY --from=build /app/target/caso-2-dependencias-1.0.0.jar /app/app.jar
COPY --from=build /app/target/lib /app/lib

EXPOSE 8083
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
