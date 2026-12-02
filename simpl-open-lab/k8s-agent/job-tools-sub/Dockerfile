FROM alpine/kubectl:1.34.2
USER root
COPY ca-bundle.crt /usr/local/share/ca-certificates/ccr.crt
RUN cat /usr/local/share/ca-certificates/ccr.crt >> /etc/ssl/certs/ca-certificates.crt 2>/dev/null || true
ARG https_proxy
ARG http_proxy
RUN apk add --no-cache openssl bash jq curl && echo OK
