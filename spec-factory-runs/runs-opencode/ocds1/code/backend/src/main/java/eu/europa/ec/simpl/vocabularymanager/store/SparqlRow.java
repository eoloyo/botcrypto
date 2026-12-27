package eu.europa.ec.simpl.vocabularymanager.store;

import java.util.Map;

public record SparqlRow(Map<String, String> values) {
    public boolean has(String name) {
        return values.get(name) != null;
    }

    public String str(String name) {
        return values.get(name);
    }

    public Integer integer(String name) {
        String value = values.get(name);
        if (value == null) return null;
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    public Long longValue(String name) {
        String value = values.get(name);
        if (value == null) return null;
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    public boolean bool(String name) {
        String value = values.get(name);
        return value != null && (value.equalsIgnoreCase("true") || value.equals("1"));
    }
}
