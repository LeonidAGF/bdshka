FROM maven:3-eclipse-temurin-21-alpine
WORKDIR /app
COPY . .
EXPOSE 4455
CMD ["mvn", "clean", "package", "-DskipTests", "exec:java", "-Dexec.mainClass=org.bdshka.Main"]
