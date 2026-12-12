package com.smartbill.common.web;

import com.smartbill.common.exception.ValidationException;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Parses {@code sort=field,dir} request parameters (the catalog's paging convention, e.g.
 * {@code sort=createdAt,desc}) against a whitelist of API field names, so clients can never sort by
 * arbitrary columns. Several {@code sort} parameters are applied in order.
 */
public final class SortParser {

    private SortParser() {
    }

    /**
     * @param params  raw values, e.g. ["createdAt,desc", "name"]
     * @param allowed API field name → entity property
     * @param fallback order when no sort is given
     */
    public static Sort parse(List<String> params, Map<String, String> allowed, Sort fallback) {
        if (params == null || params.isEmpty()) {
            return fallback;
        }
        List<Sort.Order> orders = new ArrayList<>();
        for (String param : params) {
            if (param == null || param.isBlank()) {
                continue;
            }
            String[] parts = param.split(",");
            String field = parts[0].trim();
            String property = allowed.get(field);
            if (property == null) {
                throw new ValidationException("sort", "Cannot sort by '" + field + "'; use one of " + allowed.keySet());
            }
            Sort.Direction direction = Sort.Direction.ASC;
            if (parts.length > 1) {
                String dir = parts[1].trim().toLowerCase(Locale.ROOT);
                if (!dir.equals("asc") && !dir.equals("desc")) {
                    throw new ValidationException("sort", "Sort direction must be asc or desc");
                }
                direction = dir.equals("desc") ? Sort.Direction.DESC : Sort.Direction.ASC;
            }
            orders.add(new Sort.Order(direction, property));
        }
        return orders.isEmpty() ? fallback : Sort.by(orders);
    }
}
