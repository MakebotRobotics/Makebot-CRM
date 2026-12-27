package com.makebot.crm.student;

import com.makebot.crm.contact.ContactStatus;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import org.springframework.data.jpa.domain.Specification;

public final class StudentSpecifications {
    private StudentSpecifications() {}
    public static Specification<Student> filter(String q, Long schoolId, Long centreId, String city, String grade, StudentGender gender, ContactStatus status) {
        return (root, query, cb) -> {
            var p = new ArrayList<Predicate>(); p.add(cb.equal(root.get("status"), status));
            if (schoolId != null) p.add(cb.equal(root.get("school").get("id"), schoolId));
            if (city != null && !city.isBlank()) p.add(cb.equal(cb.lower(root.get("city")), city.trim().toLowerCase()));
            if (grade != null && !grade.isBlank()) p.add(cb.equal(cb.lower(root.get("gradeClass")), grade.trim().toLowerCase()));
            if (gender != null) p.add(cb.equal(root.get("gender"), gender));
            if (q != null && !q.isBlank()) { String term = "%" + q.trim().toLowerCase() + "%"; p.add(cb.or(cb.like(cb.lower(root.get("displayName")), term), cb.like(cb.lower(root.get("email")), term), cb.like(cb.lower(root.get("phone")), term), cb.like(cb.lower(root.get("parentName")), term), cb.like(cb.lower(root.get("parentEmail")), term))); }
            if (centreId != null) { var sub = query.subquery(Long.class); var link = sub.from(StudentCentreLink.class); sub.select(link.get("student").get("id")); sub.where(cb.equal(link.get("centre").get("id"), centreId)); p.add(root.get("id").in(sub)); }
            return cb.and(p.toArray(Predicate[]::new));
        };
    }
}
