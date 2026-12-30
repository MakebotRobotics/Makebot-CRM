package com.makebot.crm.dataimport;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.makebot.crm.audit.AuditService;
import com.makebot.crm.centre.*;
import com.makebot.crm.franchisee.*;
import com.makebot.crm.mentor.*;
import com.makebot.crm.school.*;
import com.makebot.crm.student.*;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
class ImportRecords {
    record Check(String status, List<String> messages) {}
    private record Reference(String name, String city, TransferType type, Long id) {}
    private static final DateTimeFormatter DAY_FIRST = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT);

    private final JdbcTemplate db;
    private final ObjectMapper mapper;
    private final Validator validator;
    private final StudentService students;
    private final MentorService mentors;
    private final SchoolService schools;
    private final CentreService centres;
    private final FranchiseeService franchisees;
    private final AuditService audit;

    ImportRecords(JdbcTemplate db, ObjectMapper mapper, Validator validator, StudentService students,
                  MentorService mentors, SchoolService schools, CentreService centres, FranchiseeService franchisees,
                  AuditService audit) {
        this.db = db;
        this.mapper = mapper;
        this.validator = validator;
        this.students = students;
        this.mentors = mentors;
        this.schools = schools;
        this.centres = centres;
        this.franchisees = franchisees;
        this.audit = audit;
    }

    Check check(TransferType type, Map<String, String> fields, boolean autoCreate, Set<List<String>> seen, Set<List<String>> softSeen) {
        try {
            Object dto = dto(type, fields, Map.of());
            List<String> errors = validator.validate(dto).stream()
                    .map(error -> error.getPropertyPath() + ": " + error.getMessage()).sorted().toList();
            if (!errors.isEmpty()) return new Check("ERROR", errors);
            checkStoredLimits(fields);
            if (type == TransferType.STUDENTS && Objects.toString(fields.get("school"), "").contains(";")) {
                throw new IllegalArgumentException("A student can link to only one school");
            }
            var warnings = new ArrayList<String>();
            var references = references(fields);
            for (Reference reference : references) {
                if (reference.id() == null) {
                    String label = reference.type() == TransferType.SCHOOLS ? "School" : "Centre";
                    warnings.add(label + " not found: " + reference.name() + (autoCreate ? " (will create)" : " (link will be skipped)"));
                }
            }
            List<List<String>> keys = hardKeys(type, fields);
            if (keys.stream().anyMatch(seen::contains)) return new Check("DUPLICATE", List.of("Duplicate in this file"));
            if (hardDuplicate(type, dto, fields)) return new Check("DUPLICATE", List.of("Duplicate of an active database record"));
            if (dto instanceof StudentDtos.Create student && student.dateOfBirth() != null) {
                List<String> softKey = List.of(lower(student.firstName()), lower(student.lastName()), student.dateOfBirth().toString());
                if (!softSeen.add(softKey) || softDuplicate(student)) {
                    warnings.add("Possible duplicate student with the same name and date of birth");
                }
            }
            seen.addAll(keys);
            return new Check(warnings.isEmpty() ? "VALID" : "WARNING", List.copyOf(warnings));
        } catch (IllegalArgumentException ex) {
            return new Check("ERROR", List.of(ex.getMessage()));
        }
    }

    void create(TransferType type, Map<String, String> fields, boolean autoCreate, Authentication actor) {
        audit.withoutImportRowAudit(() -> {
            var links = new HashMap<String, Object>();
            var schoolIds = new LinkedHashSet<Long>();
            var centreIds = new LinkedHashSet<Long>();
            for (Reference ref : references(fields)) {
                Long id = ref.id();
                if (id == null && autoCreate) {
                    var values = new HashMap<String, String>();
                    values.put("name", ref.name());
                    if (ref.city() != null) values.put("city", ref.city());
                    id = save(dto(ref.type(), values, Map.of()), actor);
                }
                if (id != null) (ref.type() == TransferType.SCHOOLS ? schoolIds : centreIds).add(id);
            }
            if (type == TransferType.STUDENTS) {
                if (schoolIds.size() > 1) throw new IllegalArgumentException("A student can link to only one school");
                schoolIds.stream().findFirst().ifPresent(id -> links.put("schoolId", id));
                links.put("centres", centreIds.stream().map(id -> new StudentDtos.CentreInput(id, false, null, null)).toList());
            } else if (type == TransferType.MENTORS) {
                links.put("schoolIds", List.copyOf(schoolIds));
                links.put("centreIds", List.copyOf(centreIds));
            }
            save(dto(type, fields, links), actor);
            return null;
        });
    }

    private long save(Object dto, Authentication actor) {
        return switch (dto) {
            case StudentDtos.Create student -> students.create(student, actor, null).id();
            case MentorDtos.Create mentor -> mentors.create(mentor, actor, null).id();
            case SchoolDtos.Create school -> schools.create(school, actor, null).id();
            case CentreDtos.Create centre -> centres.create(centre, actor, null).id();
            case FranchiseeDtos.Create franchisee -> franchisees.create(franchisee, actor, null).id();
            default -> throw new IllegalArgumentException("Unsupported import record");
        };
    }

    private Object dto(TransferType type, Map<String, String> fields, Map<String, Object> links) {
        var data = new HashMap<String, Object>(links);
        fields.forEach((key, raw) -> {
            if (TransferType.REFERENCES.contains(key)) return;
            Object value = raw;
            if (TransferType.DATES.contains(key)) value = date(raw, key).toString();
            if ("gender".equals(key)) {
                String gender = raw.toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
                try { value = StudentGender.valueOf(gender).name(); }
                catch (IllegalArgumentException ex) { throw new IllegalArgumentException("Gender must be MALE, FEMALE, OTHER, or PREFER_NOT_TO_SAY"); }
            }
            if ("franchiseTier".equals(key)) value = raw.toUpperCase(Locale.ROOT);
            if ("experienceYears".equals(key)) {
                try {
                    BigDecimal years = new BigDecimal(raw);
                    if (years.signum() < 0 || years.compareTo(new BigDecimal("999.9")) > 0) throw new NumberFormatException();
                    value = years;
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("Experience must be a number from 0 to 999.9");
                }
            }
            data.put(key, value);
        });
        try { return mapper.convertValue(data, type.dto()); }
        catch (IllegalArgumentException ex) { throw new IllegalArgumentException("A mapped value has the wrong format"); }
    }

    private static void checkStoredLimits(Map<String, String> fields) {
        String email = fields.get("email");
        if (email != null && email.length() > 255) throw new IllegalArgumentException("Email must be at most 255 characters");
        String start = fields.get("agreementStartDate");
        String end = fields.get("agreementEndDate");
        if (start != null && end != null && date(end, "agreementEndDate").isBefore(date(start, "agreementStartDate"))) {
            throw new IllegalArgumentException("Agreement end date must not precede the start date");
        }
    }

    private List<Reference> references(Map<String, String> fields) {
        var results = new ArrayList<Reference>();
        resolve(fields, "school", TransferType.SCHOOLS, results);
        resolve(fields, "centre", TransferType.CENTRES, results);
        return results;
    }

    private void resolve(Map<String, String> fields, String key, TransferType type, List<Reference> results) {
        String raw = fields.get(key);
        if (raw == null) return;
        String[] names = raw.split(";", -1);
        String[] cities = Objects.toString(fields.get(key + "City"), "").split(";", -1);
        if (names.length > 30 || (cities.length != 1 && cities.length != names.length)) {
            throw new IllegalArgumentException("Use up to 30 " + key + " names and matching cities, separated by semicolons");
        }
        for (int i = 0; i < names.length; i++) {
            String name = names[i].strip();
            String city = cities[cities.length == 1 ? 0 : i].strip();
            if (name.isEmpty() || name.length() > 255 || city.length() > 100) {
                throw new IllegalArgumentException("Invalid " + key + " name or city");
            }
            List<Long> matches = db.queryForList("""
                    select id from contacts where contact_type=? and status='ACTIVE'
                    and lower(display_name)=lower(?) and (?='' or lower(city)=lower(?)) order by id limit 2
                    """, Long.class, type.discriminator(), name, city, city);
            if (matches.size() > 1) throw new IllegalArgumentException("More than one " + key + " matches " + name + "; include the city");
            results.add(new Reference(name, city.isEmpty() ? null : city, type, matches.stream().findFirst().orElse(null)));
        }
    }

    private boolean hardDuplicate(TransferType type, Object dto, Map<String, String> fields) {
        if (dto instanceof FranchiseeDtos.Create franchisee) return !franchisees.duplicates(franchisee).isEmpty();
        if (dto instanceof StudentDtos.Create || dto instanceof MentorDtos.Create) {
            return fields.get("email") != null && Boolean.TRUE.equals(db.queryForObject("""
                    select exists(select from contacts where contact_type=? and status='ACTIVE' and lower(email)=lower(?))
                    """, Boolean.class, type.discriminator(), fields.get("email")));
        }
        return Boolean.TRUE.equals(db.queryForObject("""
                select exists(select from contacts where contact_type=? and status='ACTIVE'
                    and lower(display_name)=lower(?) and lower(coalesce(city,''))=lower(?))
                """, Boolean.class, type.discriminator(), fields.get("name"), Objects.toString(fields.get("city"), "")));
    }

    private boolean softDuplicate(StudentDtos.Create student) {
        return Boolean.TRUE.equals(db.queryForObject("""
                select exists(select from students s join contacts c on c.id=s.contact_id
                    where c.status='ACTIVE' and lower(s.first_name)=lower(?) and lower(coalesce(s.last_name,''))=lower(?)
                        and s.date_of_birth=?)
                """, Boolean.class, student.firstName(), Objects.toString(student.lastName(), ""), student.dateOfBirth()));
    }

    private static List<List<String>> hardKeys(TransferType type, Map<String, String> fields) {
        if (type == TransferType.STUDENTS || type == TransferType.MENTORS) {
            return fields.containsKey("email") ? List.of(List.of("email", lower(fields.get("email")))) : List.of();
        }
        var keys = new ArrayList<List<String>>();
        keys.add(List.of("name", lower(fields.get("name")), lower(fields.get("city"))));
        if (type == TransferType.FRANCHISEES && fields.containsKey("franchiseCode")) keys.add(List.of("code", lower(fields.get("franchiseCode"))));
        return keys;
    }

    private static LocalDate date(String value, String field) {
        for (DateTimeFormatter format : List.of(DateTimeFormatter.ISO_LOCAL_DATE, DAY_FIRST)) {
            try { return LocalDate.parse(value, format); }
            catch (DateTimeParseException ignored) { }
        }
        throw new IllegalArgumentException(field + ": use dd/MM/yyyy or yyyy-MM-dd");
    }

    private static String lower(String value) { return Objects.toString(value, "").toLowerCase(Locale.ROOT); }
}
