FROM secoresearch/fuseki:6.4.0@sha256:1b3c2cc9366399f10442f6d72bc278cc695cae0acbb870d7503f81c26ad54a01
USER root
WORKDIR /tmp/packages
COPY docker/packages/fuseki/ /tmp/packages/
RUN sha256sum -c SHA256SUMS && apk add --no-network ./*.apk && rm -rf /tmp/packages && rm -f /javalibs/silk-arq-1.0.0-SNAPSHOT-with-dependencies.jar
WORKDIR /
USER 9008:0
