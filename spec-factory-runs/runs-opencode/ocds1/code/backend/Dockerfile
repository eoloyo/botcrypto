FROM eclipse-temurin@sha256:db4cf61361c5cea7f09b6bbfecfc909f5be488e00f8fb03a17c4426df1e05a25
WORKDIR /app
COPY target/vocabulary-manager.jar /app/app.jar
RUN chmod 644 /app/app.jar
USER 65534:65534
EXPOSE 8080 8081
ENTRYPOINT ["java","-XX:MaxRAMPercentage=75","-Djava.security.egd=file:/dev/./urandom","-jar","/app/app.jar"]
