FROM nginx:1.31.11-alpine@sha256:25a0ee122bb000ec1286aa01f6dd34c8e01fb1a2c730e723398c513093cdc2c8
WORKDIR /tmp/packages
COPY docker/packages/alpine/ /tmp/packages/
RUN sha256sum -c SHA256SUMS && apk add --no-network ./*.apk && rm -rf /tmp/packages
WORKDIR /
COPY ui/dist /usr/share/nginx/html
EXPOSE 80 8080
