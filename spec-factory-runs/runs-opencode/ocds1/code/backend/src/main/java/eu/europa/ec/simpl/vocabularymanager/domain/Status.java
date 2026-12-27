package eu.europa.ec.simpl.vocabularymanager.domain;

public enum Status {
    ACTIVE,
    DEPRECATED;

    public static Status parse(String value) {
        if (value == null) return null;
        for (Status status : values()) {
            if (status.name().equals(value)) return status;
        }
        return null;
    }

    public String label() {
        return this == ACTIVE ? "Active" : "Deprecated";
    }
}
