package com.makebot.crm.directory;

import com.makebot.crm.centre.Centre;
import com.makebot.crm.centre.CentreRepository;
import com.makebot.crm.centre.CentreService;
import com.makebot.crm.contact.ContactStatus;
import com.makebot.crm.mentor.Mentor;
import com.makebot.crm.mentor.MentorRepository;
import com.makebot.crm.mentor.MentorService;
import com.makebot.crm.school.School;
import com.makebot.crm.school.SchoolRepository;
import com.makebot.crm.school.SchoolService;
import com.makebot.crm.student.Student;
import com.makebot.crm.student.StudentGender;
import com.makebot.crm.student.StudentRepository;
import com.makebot.crm.student.StudentService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class DirectoryService {
    private static final int MAX_IDS = 50_000;
    private final com.makebot.crm.franchisee.FranchiseeService franchisees;
    private final com.makebot.crm.franchisee.FranchiseeRepository franchiseeRepository;
    private final SchoolService schools;
    private final CentreService centres;
    private final MentorService mentors;
    private final StudentService students;
    private final SchoolRepository schoolRepository;
    private final CentreRepository centreRepository;
    private final MentorRepository mentorRepository;
    private final StudentRepository studentRepository;
    private final JdbcTemplate jdbc;

    public DirectoryService(SchoolService schools, CentreService centres, MentorService mentors, StudentService students,
                            SchoolRepository schoolRepository, CentreRepository centreRepository,
                            MentorRepository mentorRepository, StudentRepository studentRepository, JdbcTemplate jdbc,com.makebot.crm.franchisee.FranchiseeService franchisees,
                            com.makebot.crm.franchisee.FranchiseeRepository franchiseeRepository) {
        this.franchisees=franchisees; this.franchiseeRepository=franchiseeRepository;
        this.schools = schools; this.centres = centres; this.mentors = mentors; this.students = students;
        this.schoolRepository = schoolRepository; this.centreRepository = centreRepository;
        this.mentorRepository = mentorRepository; this.studentRepository = studentRepository; this.jdbc = jdbc;
    }

    public List<DirectoryDtos.LookupItem> lookup(String type, String q, int limit) {
        validateLimit(limit, 50);
        String term = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        return switch (type.toLowerCase(Locale.ROOT)) {
            case "schools" -> schoolRepository.findAll((root, query, cb) -> cb.and(
                    cb.equal(root.get("status"), ContactStatus.ACTIVE),
                    cb.like(cb.lower(root.get("displayName")), "%" + term + "%")),
                    PageRequest.of(0, limit, org.springframework.data.domain.Sort.by("displayName").ascending()))
                    .stream().map(this::lookupItem).toList();
            case "centres" -> centreRepository.findAll((root, query, cb) -> cb.and(
                    cb.equal(root.get("status"), ContactStatus.ACTIVE),
                    cb.like(cb.lower(root.get("displayName")), "%" + term + "%")),
                    PageRequest.of(0, limit, org.springframework.data.domain.Sort.by("displayName").ascending()))
                    .stream().map(this::lookupItem).toList();
            case "franchisees" -> franchiseeRepository.findAll((root, query, cb) -> cb.and(
                    cb.equal(root.get("status"), ContactStatus.ACTIVE),
                    cb.like(cb.lower(root.get("displayName")), "%" + term + "%")),
                    PageRequest.of(0, limit, org.springframework.data.domain.Sort.by("displayName").ascending()))
                    .stream().map(this::lookupItem).toList();
            case "mentors" -> mentorRepository.findAll((root, query, cb) -> cb.and(
                    cb.equal(root.get("status"), ContactStatus.ACTIVE),
                    cb.like(cb.lower(root.get("displayName")), "%" + term + "%")),
                    PageRequest.of(0, limit, org.springframework.data.domain.Sort.by("displayName").ascending()))
                    .stream().map(this::lookupItem).toList();
            default -> throw new IllegalArgumentException("Unknown lookup type: " + type);
        };
    }

    public DirectoryDtos.SearchResponse search(String q, int limit) {
        if (q == null || q.trim().length() < 2) throw new IllegalArgumentException("Search text must have at least 2 characters");
        validateLimit(limit, 50);
        String term = q.trim().toLowerCase(Locale.ROOT);
        var page = PageRequest.of(0, limit, org.springframework.data.domain.Sort.by("displayName").ascending());
        return new DirectoryDtos.SearchResponse(
                studentRepository.findAll((root, query, cb) -> cb.and(cb.equal(root.get("status"), ContactStatus.ACTIVE),
                        cb.or(cb.like(cb.lower(root.get("displayName")), "%" + term + "%"), cb.like(cb.lower(root.get("email")), "%" + term + "%"), cb.like(cb.lower(root.get("phone")), "%" + term + "%"))), page).stream().map(s -> item(s, "student")).toList(),
                schoolRepository.findAll((root, query, cb) -> cb.and(cb.equal(root.get("status"), ContactStatus.ACTIVE),
                        cb.or(cb.like(cb.lower(root.get("displayName")), "%" + term + "%"), cb.like(cb.lower(root.get("email")), "%" + term + "%"), cb.like(cb.lower(root.get("phone")), "%" + term + "%"))), page).stream().map(s -> item(s, "school")).toList(),
                mentorRepository.findAll((root, query, cb) -> cb.and(cb.equal(root.get("status"), ContactStatus.ACTIVE),
                        cb.or(cb.like(cb.lower(root.get("displayName")), "%" + term + "%"), cb.like(cb.lower(root.get("email")), "%" + term + "%"), cb.like(cb.lower(root.get("phone")), "%" + term + "%"))), page).stream().map(s -> item(s, "mentor")).toList(),
                centreRepository.findAll((root, query, cb) -> cb.and(cb.equal(root.get("status"), ContactStatus.ACTIVE),
                        cb.or(cb.like(cb.lower(root.get("displayName")), "%" + term + "%"), cb.like(cb.lower(root.get("email")), "%" + term + "%"), cb.like(cb.lower(root.get("phone")), "%" + term + "%"))), page).stream().map(s -> item(s, "centre")).toList(),
                franchiseeRepository.findAll((root, query, cb) -> cb.and(cb.equal(root.get("status"), ContactStatus.ACTIVE),
                        cb.or(cb.like(cb.lower(root.get("displayName")), "%" + term + "%"), cb.like(cb.lower(root.get("email")), "%" + term + "%"), cb.like(cb.lower(root.get("phone")), "%" + term + "%"))), page).stream().map(s -> item(s, "franchisee")).toList());
    }

    public DirectoryDtos.IdResponse ids(String type, DirectoryDtos.IdRequest request) {
        return matchingIds(type, request, false);
    }

    public DirectoryDtos.IdResponse exportIds(String type, DirectoryDtos.IdRequest request) {
        return matchingIds(type, request, true);
    }

    private DirectoryDtos.IdResponse matchingIds(String type, DirectoryDtos.IdRequest request, boolean export) {
        Map<String, Object> f = request == null || request.filters() == null ? Map.of() : request.filters();
        var excluded = request == null || request.excludeIds() == null
                ? java.util.Set.<Long>of() : new java.util.HashSet<>(request.excludeIds());
        int limit = MAX_IDS + 1 + (export ? excluded.size() : 0);
        ContactStatus status = enumValue(f, "status", ContactStatus.class, ContactStatus.ACTIVE);
        String q = stringValue(f, "q");
        List<Long> ids = switch (type.toLowerCase(Locale.ROOT)) {
            case "schools" -> schools.matchingIds(q, stringValue(f, "city"), stringValue(f, "state"), stringValue(f, "board"), status, limit);
            case "centres" -> centres.matchingIds(q, stringValue(f, "city"), stringValue(f, "state"), stringValue(f, "centreType"), longValue(f,"franchiseeId"), status, limit);
            case "franchisees" -> franchisees.matchingIds(q,stringValue(f,"city"),stringValue(f,"state"),stringValue(f,"franchiseTier"),stringValue(f,"territory"),status,limit);
            case "mentors" -> mentors.matchingIds(q, stringValue(f, "city"), stringValue(f, "specialisation"), longValue(f, "schoolId"), longValue(f, "centreId"), status, limit);
            case "students" -> students.matchingIds(q, longValue(f, "schoolId"), longValue(f, "centreId"), stringValue(f, "city"), stringValue(f, "grade"), enumValue(f, "gender", StudentGender.class, null), status, limit);
            default -> throw new IllegalArgumentException("Unknown directory type: " + type);
        };
        if (!export && ids.size() > MAX_IDS) throw new com.makebot.crm.common.exception.BusinessRuleException("More than 50000 matching records");
        ids = ids.stream().filter(id -> !excluded.contains(id)).toList();
        if (ids.size() > MAX_IDS) throw new com.makebot.crm.common.exception.BusinessRuleException("Export supports at most 50,000 records.");
        return new DirectoryDtos.IdResponse(ids.size(), ids);
    }

    public DirectoryDtos.DashboardSummary dashboard() {
        Map<String, Long> totals = counts(ContactStatus.ACTIVE);
        Map<String, Long> archived = counts(ContactStatus.ARCHIVED);
        List<DirectoryDtos.Recent> recent = jdbc.query("select id, contact_type, display_name, created_at from contacts order by created_at desc limit 10",
                (rs, row) -> new DirectoryDtos.Recent(rs.getLong("id"), rs.getString("contact_type").toLowerCase(Locale.ROOT), rs.getString("display_name"), rs.getTimestamp("created_at").toInstant()));
        return new DirectoryDtos.DashboardSummary(totals, archived, recent, new DirectoryDtos.EmailStats(0, 0, 0));
    }

    private Map<String, Long> counts(ContactStatus status) {
        return Map.of("franchisees",franchiseeRepository.count((root,query,cb)->cb.equal(root.get("status"),status)), "students", studentRepository.count((root, query, cb) -> cb.equal(root.get("status"), status)),
                "schools", schoolRepository.count((root, query, cb) -> cb.equal(root.get("status"), status)),
                "mentors", mentorRepository.count((root, query, cb) -> cb.equal(root.get("status"), status)),
                "centres", centreRepository.count((root, query, cb) -> cb.equal(root.get("status"), status)));
    }
    private DirectoryDtos.Item item(com.makebot.crm.contact.Contact c, String type) { return new DirectoryDtos.Item(c.getId(), type, c.getDisplayName(), c.getEmail(), c.getPhone(), c.getCity()); }
    private DirectoryDtos.LookupItem lookupItem(com.makebot.crm.contact.Contact c) { return new DirectoryDtos.LookupItem(c.getId(), c.getDisplayName(), c.getCity(),c instanceof com.makebot.crm.franchisee.Franchisee f?f.getFranchiseCode():null); }
    private static void validateLimit(int limit, int max) { if (limit < 1 || limit > max) throw new IllegalArgumentException("limit must be between 1 and " + max); }
    private static String stringValue(Map<String, Object> f, String key) { Object value = f.get(key); return value == null ? null : String.valueOf(value); }
    private static Long longValue(Map<String, Object> f, String key) { Object value = f.get(key); if (value == null || String.valueOf(value).isBlank()) return null; try { return Long.valueOf(String.valueOf(value)); } catch (NumberFormatException e) { throw new IllegalArgumentException("Invalid " + key); } }
    private static <E extends Enum<E>> E enumValue(Map<String, Object> f, String key, Class<E> type, E defaultValue) { String value = stringValue(f, key); if (value == null || value.isBlank()) return defaultValue; try { return Enum.valueOf(type, value.toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException e) { throw new IllegalArgumentException("Invalid " + key); } }
}
