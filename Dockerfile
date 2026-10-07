# =====================================================================
# Imagen de la aplicación para Render (o cualquier servidor con Docker)
# Etapa 1: compila el proyecto con Maven.   Etapa 2: imagen final, solo con Java y el .jar
# No contiene contraseñas: los datos secretos llegan como variables de entorno al ejecutarse.
# =====================================================================

# ---------- Etapa 1: compilar ----------
FROM maven:3.9-eclipse-temurin-21 AS compilar
WORKDIR /proyecto

# Primero solo el pom.xml: así Docker reutiliza las dependencias ya descargadas si el pom no cambió
COPY pom.xml .
RUN mvn -B -q dependency:go-offline || true

COPY src ./src
# -DskipTests: las pruebas necesitan una base de datos y aquí no hay ninguna (se ejecutan en tu PC)
RUN mvn -B -q -DskipTests package

# ---------- Etapa 2: ejecutar ----------
FROM eclipse-temurin:21-jre
WORKDIR /app

# La aplicación no se ejecuta como administrador del contenedor
RUN useradd --system --uid 1001 biblioteca \
    && mkdir -p /app/uploads \
    && chown -R biblioteca /app
USER biblioteca

COPY --from=compilar /proyecto/target/*.jar app.jar

# Hora de Lima: los turnos, las fechas límite y las 24 h de las reservas dependen de la hora del servidor
# MaxRAMPercentage: Java usa como máximo el 75 % de la memoria del contenedor (el plan gratuito tiene 512 MB)
ENV TZ=America/Lima \
    JAVA_TOOL_OPTIONS="-Duser.timezone=America/Lima -XX:MaxRAMPercentage=75"

# Render entrega el puerto en la variable PORT (10000 por defecto); application.properties ya la lee
EXPOSE 10000

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
