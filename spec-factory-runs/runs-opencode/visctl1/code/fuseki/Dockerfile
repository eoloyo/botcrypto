# The store image of the build profile (E3), minus one unrelated research jar
# (silk-arq with bundled dependencies) that carries an old log4j with 21 CRITICAL
# and 32 HIGH findings. The jar is not part of Fuseki; Fuseki's own libraries are
# current (log4j 2.26.1, no findings). No downloads happen in this image.
FROM secoresearch/fuseki@sha256:7bc1b2a10e2e4dd3c32519964dc514b8e3f0b98840c7e38d3891abaaab7c696e
USER root
RUN rm -f /javalibs/silk-arq-1.0.0-SNAPSHOT-with-dependencies.jar
USER 9008
