FROM mirror.gcr.io/library/nginx:1-alpine
# The Simpl FE charts run nginx as runAsUser 65532 (nonroot), caps dropped. Public nginx writes
# temp dirs under /var/cache/nginx and its pid under /var/run as root by default, which 65532
# cannot do -> "mkdir client_temp: Permission denied". Make the runtime paths writable by any uid.
RUN set -eux; \
    chmod -R 0777 /var/cache/nginx /var/log/nginx; \
    chmod 0777 /var/run /run /tmp; \
    : > /run/nginx.pid; chmod 0666 /run/nginx.pid; \
    ln -sf /run/nginx.pid /var/run/nginx.pid
