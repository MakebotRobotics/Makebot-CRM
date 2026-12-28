package com.makebot.crm.contact;

import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import org.springframework.data.jpa.domain.Specification;

public final class ContactSpecifications {
    private ContactSpecifications() {}

    public static <T extends Contact> Specification<T> matchesText(String attribute, String value) {
        return (root, query, cb) -> {
            if (value == null || value.isBlank()) return cb.conjunction();
            return cb.equal(cb.lower(root.get(attribute)), value.trim().toLowerCase(java.util.Locale.ROOT));
        };
    }

    public static <T extends Contact> Specification<T> filter(String q, String city, String state, ContactStatus status) {
        return (root, query, cb) -> {
            var predicates = new ArrayList<Predicate>();
            predicates.add(cb.equal(root.get("status"), status));
            if (city != null && !city.isBlank()) predicates.add(cb.equal(cb.lower(root.get("city")), city.trim().toLowerCase()));
            if (state != null && !state.isBlank()) predicates.add(cb.equal(cb.lower(root.get("state")), state.trim().toLowerCase()));
            if (q != null && !q.isBlank()) { String term = "%" + q.trim().toLowerCase() + "%";
                predicates.add(cb.or(cb.like(cb.lower(root.get("displayName")), term), cb.like(cb.lower(root.get("email")), term), cb.like(cb.lower(root.get("phone")), term))); }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
