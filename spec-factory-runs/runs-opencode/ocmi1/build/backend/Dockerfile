FROM eclipse-temurin:21-jre-noble@sha256:24993b031606539deb2743c4623a63285995177fcabbf8f99378a241dddab5f7
WORKDIR /tmp/packages
COPY docker/packages/ubuntu/ /tmp/packages/
RUN sha256sum -c SHA256SUMS && dpkg -i ./*.deb && rm -rf /tmp/packages
WORKDIR /app
COPY backend/target/vocabulary-manager-1.0.0.jar /app/vocabulary-manager.jar
EXPOSE 8080 8081
USER 10001:10001
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/vocabulary-manager.jar"]
