package com.smartbill.common.dto;

import java.util.List;

/**
 * One page of results. Field names match the Angular client's {@code Page<T>}
 * ({@code items, total, page, size}); {@code page} is zero-based.
 */
public record PaginatedResponse<T>(List<T> items, long total, int page, int size, int totalPages) {

    public PaginatedResponse {
        if (page < 0) {
            throw new IllegalArgumentException("page must be >= 0");
        }
        if (size < 1) {
            throw new IllegalArgumentException("size must be >= 1");
        }
        if (total < 0) {
            throw new IllegalArgumentException("total must be >= 0");
        }
        items = items == null ? List.of() : List.copyOf(items);
    }

    public static <T> PaginatedResponse<T> of(List<T> items, long total, int page, int size) {
        int totalPages = size < 1 ? 0 : (int) ((total + size - 1) / size);
        return new PaginatedResponse<>(items, total, page, size, totalPages);
    }

    public boolean hasNext() {
        return page + 1 < totalPages;
    }
}
