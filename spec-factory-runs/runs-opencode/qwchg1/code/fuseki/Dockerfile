# Own store image of the Vocabulary Manager stack (service `fuseki`).
#
# Base: the pinned secoresearch/fuseki:6.4.0 image named by E3, with exactly one
# change: its bundled Silk link-discovery integration jar
# (/javalibs/silk-arq-1.0.0-SNAPSHOT-with-dependencies.jar) is deleted. The server
# never loads it (SECURITY-SCAN.md section 3.4: fuseki-server.jar sits first on the
# classpath and no server class references the Silk packages), and the jar carries
# all 21 CRITICAL findings of the base image. The owner decision of 2026-12-29
# allows a build to remove unused parts of a third-party image when they carry
# CRITICAL findings, written down as a deviation in DEVIATIONS.md. No code is
# copied or patched; one unused file is removed. User, entrypoint, command,
# environment and volumes are inherited unchanged, so every script keeps working.
FROM secoresearch/fuseki:6.4.0@sha256:7bc1b2a10e2e4dd3c32519964dc514b8e3f0b98840c7e38d3891abaaab7c696e

USER root
RUN rm /javalibs/silk-arq-1.0.0-SNAPSHOT-with-dependencies.jar
USER 9008
