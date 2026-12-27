package eu.europa.ec.simpl.vocabularymanager.domain;

import java.util.List;

public record PageResult<T>(List<T> items, long total, int page, int pageSize) {
    public int totalPages() {
        if (total == 0) return 0;
        return (int) ((total + pageSize - 1) / pageSize);
    }
}
