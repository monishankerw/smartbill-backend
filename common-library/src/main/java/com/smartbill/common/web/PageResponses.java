package com.smartbill.common.web;

import com.smartbill.common.dto.PaginatedResponse;
import org.springframework.data.domain.Page;

import java.util.function.Function;

/** Converts Spring Data pages into the client-facing {@link PaginatedResponse}. */
public final class PageResponses {

    private PageResponses() {
    }

    public static <T> PaginatedResponse<T> from(Page<T> page) {
        return new PaginatedResponse<>(page.getContent(), page.getTotalElements(), page.getNumber(),
                Math.max(page.getSize(), 1), page.getTotalPages());
    }

    public static <E, D> PaginatedResponse<D> from(Page<E> page, Function<? super E, ? extends D> mapper) {
        return from(page.map(mapper));
    }
}
