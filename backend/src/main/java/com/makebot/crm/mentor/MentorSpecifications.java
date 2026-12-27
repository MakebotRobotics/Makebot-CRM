package com.makebot.crm.mentor;

import com.makebot.crm.contact.ContactStatus;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import org.springframework.data.jpa.domain.Specification;

public final class MentorSpecifications {
    private MentorSpecifications() {}
    public static Specification<Mentor> filter(String q, String city, String specialisation,
                                                Long schoolId, Long centreId, ContactStatus status) {
        return (root, query, cb) -> {
            var predicates = new ArrayList<Predicate>();
            predicates.add(cb.equal(root.get("status"), status));
            if (city != null && !city.isBlank()) predicates.add(cb.equal(cb.lower(root.get("city")), city.trim().toLowerCase()));
            if (specialisation != null && !specialisation.isBlank()) predicates.add(cb.equal(cb.lower(root.get("specialisation")), specialisation.trim().toLowerCase()));
            if (q != null && !q.isBlank()) {
                String term = "%" + q.trim().toLowerCase() + "%";
                predicates.add(cb.or(cb.like(cb.lower(root.get("displayName")), term),
                        cb.like(cb.lower(root.get("email")), term), cb.like(cb.lower(root.get("phone")), term)));
            }
            if (schoolId != null) {
                var subquery = query.subquery(Long.class);
                var link = subquery.from(MentorSchoolLink.class);
                subquery.select(link.get("mentor").get("id"));
                subquery.where(cb.equal(link.get("school").get("id"), schoolId));
                predicates.add(root.get("id").in(subquery));
            }
            if (centreId != null) {
                var subquery = query.subquery(Long.class);
                var link = subquery.from(MentorCentreLink.class);
                subquery.select(link.get("mentor").get("id"));
                subquery.where(cb.equal(link.get("centre").get("id"), centreId));
                predicates.add(root.get("id").in(subquery));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
