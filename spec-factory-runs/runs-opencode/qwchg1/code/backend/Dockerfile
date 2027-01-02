FROM eclipse-temurin:21-jre-noble@sha256:24993b031606539deb2743c4623a63285995177fcabbf8f99378a241dddab5f7
WORKDIR /app
# The jar is built on the host by stack.sh (mvn package) and copied in; nothing is
# downloaded inside the image.
COPY target/vocabulary-manager.jar /app/app.jar
EXPOSE 8080 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
