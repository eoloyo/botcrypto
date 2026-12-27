package eu.europa.ec.simpl.vocabularymanager.security;

public record TraceContext(String traceId, String correlationId, String traceparent) {}
