FROM openjdk:21-ea-21-oracle

WORKDIR /app

# Copier le JAR
COPY target/auth-service-*.jar app.jar

# Exposer le port
EXPOSE 8080

# Commande de démarrage
ENTRYPOINT ["java", "-jar", "app.jar"]