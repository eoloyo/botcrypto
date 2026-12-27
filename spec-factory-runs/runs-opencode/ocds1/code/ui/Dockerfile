FROM nginx@sha256:25a0ee122bb000ec1286aa01f6dd34c8e01fb1a2c730e723398c513093cdc2c8 AS nginxbase
FROM scratch
COPY --from=nginxbase /usr/sbin/nginx /usr/sbin/nginx
COPY --from=nginxbase /lib/ld-musl-x86_64.so.1 /lib/
COPY --from=nginxbase /usr/lib/libpcre2-8.so.0 /usr/lib/
COPY --from=nginxbase /usr/lib/libssl.so.3 /usr/lib/
COPY --from=nginxbase /usr/lib/libcrypto.so.3 /usr/lib/
COPY --from=nginxbase /usr/lib/libz.so.1 /usr/lib/
COPY --from=nginxbase /etc/passwd /etc/passwd
COPY --from=nginxbase /etc/group /etc/group
COPY --from=nginxbase /etc/nginx/mime.types /etc/nginx/mime.types
COPY nginx-main.conf /etc/nginx/nginx.conf
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --chmod=755 dist/ /usr/share/nginx/html/
EXPOSE 8080
ENTRYPOINT ["/usr/sbin/nginx", "-g", "daemon off;"]
