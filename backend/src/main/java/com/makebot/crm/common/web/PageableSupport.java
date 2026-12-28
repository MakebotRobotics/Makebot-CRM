package com.makebot.crm.common.web;

import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public final class PageableSupport {
    private PageableSupport() {}

    public static Pageable create(int page, int size, String sort, Set<String> allowedFields) {
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Invalid page or size");
        String value = sort == null || sort.isBlank() ? "displayName,asc" : sort.trim();
        String[] parts = value.split(",", -1);
        if (parts.length > 2 || value.contains("[") || value.contains("]")) throw new IllegalArgumentException("Invalid sort field");
        String requested = parts[0].trim();
        String field = requested.equals("name") ? "displayName" : requested;
        if (!allowedFields.contains(requested) && !allowedFields.contains(field)) throw new IllegalArgumentException("Invalid sort field");
        Sort.Direction direction;
        try { direction = parts.length == 2 ? Sort.Direction.fromString(parts[1].trim()) : Sort.Direction.ASC; }
        catch (IllegalArgumentException ex) { throw new IllegalArgumentException("Invalid sort direction"); }
        return PageRequest.of(page, size, Sort.by(direction, field));
    }

    public static Pageable createUnsorted(int page, int size, String sort, Set<String> allowedFields) {
        create(page, size, sort, allowedFields);
        return PageRequest.of(page, size);
    }
}
