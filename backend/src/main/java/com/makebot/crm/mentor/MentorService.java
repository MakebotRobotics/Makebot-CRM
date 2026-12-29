package com.makebot.crm.mentor;

import com.makebot.crm.audit.AuditService;
import com.makebot.crm.centre.Centre;
import com.makebot.crm.centre.CentreRepository;
import com.makebot.crm.common.exception.BusinessRuleException;
import com.makebot.crm.common.exception.ConcurrentModificationAppException;
import com.makebot.crm.common.exception.DuplicateException;
import com.makebot.crm.common.exception.ResourceNotFoundException;
import com.makebot.crm.contact.ContactStatus;
import com.makebot.crm.contact.PageResponse;
import com.makebot.crm.school.School;
import com.makebot.crm.school.SchoolRepository;
import com.makebot.crm.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MentorService {
    private final MentorRepository mentors;
    private final MentorSchoolLinkRepository schoolLinks;
    private final MentorCentreLinkRepository centreLinks;
    private final SchoolRepository schools;
    private final CentreRepository centres;
    private final UserRepository users;
    private final AuditService audit;
    private final MentorMapper mapper;

    public MentorService(MentorRepository mentors, MentorSchoolLinkRepository schoolLinks,
                         MentorCentreLinkRepository centreLinks, SchoolRepository schools,
                         CentreRepository centres, UserRepository users, AuditService audit,
                         MentorMapper mapper) {
        this.mentors = mentors; this.schoolLinks = schoolLinks; this.centreLinks = centreLinks;
        this.schools = schools; this.centres = centres; this.users = users; this.audit = audit; this.mapper = mapper;
    }

    public PageResponse<MentorDtos.Response> list(String q, String city, String specialisation,
                                                   Long schoolId, Long centreId, ContactStatus status,
                                                   Pageable pageable) {
        Page<Mentor> page = mentors.findAll(MentorSpecifications.filter(q, city, specialisation, schoolId, centreId, status), pageable);
        return new PageResponse<>(page.getContent().stream().map(mapper::toResponse).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
    public List<Long> matchingIds(String q, String city, String specialisation, Long schoolId, Long centreId,
                                  ContactStatus status, int max) {
        return mentors.findAll(MentorSpecifications.filter(q, city, specialisation, schoolId, centreId, status),
                org.springframework.data.domain.PageRequest.of(0, max, org.springframework.data.domain.Sort.by("id").ascending()))
                .stream().map(Mentor::getId).toList();
    }

    public Mentor get(Long id) {
        return mentors.findById(id).orElseThrow(() -> new ResourceNotFoundException("Mentor not found: " + id));
    }

    @Transactional(readOnly = true)
    public MentorDtos.Response response(Long id) { return detailed(get(id)); }

    @Transactional
    public MentorDtos.Response create(MentorDtos.Create request, Authentication auth, HttpServletRequest httpRequest) {
        checkDuplicate(request.email());
        Mentor mentor = new Mentor();
        apply(mentor, request);
        mentor.setDisplayName(displayName(request.firstName(), request.lastName()));
        var user = currentUser(auth);
        mentor.setCreatedBy(user); mentor.setUpdatedBy(user);
        Mentor saved = save(mentor);
        for (Long schoolId : safeIds(request.schoolIds())) linkSchool(saved.getId(), schoolId, null, null, auth, httpRequest);
        for (Long centreId : safeIds(request.centreIds())) linkCentre(saved.getId(), centreId, null, null, auth, httpRequest);
        audit.record("CREATE", "MENTOR", saved.getId(), null, values(saved), auth, httpRequest);
        return detailed(saved);
    }

    @Transactional
    public MentorDtos.Response update(Long id, MentorDtos.Update request, Authentication auth, HttpServletRequest httpRequest) {
        Mentor mentor = get(id);
        if (!Objects.equals(mentor.getVersion(), request.version())) throw new ConcurrentModificationAppException();
        Map<String, Object> old = values(mentor);
        apply(mentor, request);
        mentor.setDisplayName(displayName(request.firstName(), request.lastName()));
        mentor.setUpdatedBy(currentUser(auth));
        Mentor saved = save(mentor);
        audit.record("UPDATE", "MENTOR", id, old, values(saved), auth, httpRequest);
        return detailed(saved);
    }

    @Transactional
    public Map<String, Object> archive(Long id, Authentication auth, HttpServletRequest request) {
        Mentor mentor = get(id); Map<String, Object> old = values(mentor);
        mentor.setStatus(ContactStatus.ARCHIVED); mentor.setArchivedAt(Instant.now()); mentor.setUpdatedBy(currentUser(auth));
        save(mentor); audit.record("ARCHIVE", "MENTOR", id, old, values(mentor), auth, request);
        return Map.of("id", id, "status", mentor.getStatus());
    }

    @Transactional
    public MentorDtos.Response restore(Long id, Authentication auth, HttpServletRequest request) {
        Mentor mentor = get(id); Map<String, Object> old = values(mentor);
        mentor.setStatus(ContactStatus.ACTIVE); mentor.setArchivedAt(null); mentor.setUpdatedBy(currentUser(auth));
        Mentor saved = save(mentor); audit.record("RESTORE", "MENTOR", id, old, values(saved), auth, request);
        return detailed(saved);
    }

    public List<MentorDtos.Response> duplicates(MentorDtos.Create request) {
        return mentors.findActiveByEmail(request.email(), ContactStatus.ACTIVE).stream().map(this::detailed).toList();
    }

    @Transactional
    public void linkSchool(Long mentorId, Long schoolId, MentorDtos.LinkRequest request,
                           Authentication auth, HttpServletRequest httpRequest) {
        linkSchool(mentorId, schoolId, request == null ? null : request.role(),
                request == null ? null : request.since(), auth, httpRequest);
    }

    private void linkSchool(Long mentorId, Long schoolId, String role, java.time.LocalDate since,
                            Authentication auth, HttpServletRequest httpRequest) {
        Mentor mentor = get(mentorId); School school = schools.findById(schoolId)
                .orElseThrow(() -> new ResourceNotFoundException("School not found: " + schoolId));
        if (school.getStatus() != ContactStatus.ACTIVE) throw new BusinessRuleException("Archived schools cannot be linked");
        MentorSchoolLink link = schoolLinks.findByMentorIdAndSchoolId(mentorId, schoolId).orElse(null);
        if (link == null) { link = schoolLinks.save(new MentorSchoolLink(mentor, school, role, since)); }
        else { link.setRole(role); link.setSince(since); }
        audit.record("LINK", "MENTOR_SCHOOL", mentorId, null, Map.of("schoolId", schoolId), auth, httpRequest);
    }

    @Transactional
    public void unlinkSchool(Long mentorId, Long schoolId, Authentication auth, HttpServletRequest request) {
        get(mentorId); schoolLinks.findByMentorIdAndSchoolId(mentorId, schoolId).ifPresent(schoolLinks::delete);
        audit.record("UNLINK", "MENTOR_SCHOOL", mentorId, Map.of("schoolId", schoolId), null, auth, request);
    }

    @Transactional
    public void linkCentre(Long mentorId, Long centreId, MentorDtos.LinkRequest request,
                           Authentication auth, HttpServletRequest httpRequest) {
        linkCentre(mentorId, centreId, request == null ? null : request.role(),
                request == null ? null : request.since(), auth, httpRequest);
    }

    private void linkCentre(Long mentorId, Long centreId, String role, java.time.LocalDate since,
                            Authentication auth, HttpServletRequest httpRequest) {
        Mentor mentor = get(mentorId); Centre centre = centres.findById(centreId)
                .orElseThrow(() -> new ResourceNotFoundException("Centre not found: " + centreId));
        if (centre.getStatus() != ContactStatus.ACTIVE) throw new BusinessRuleException("Archived centres cannot be linked");
        MentorCentreLink link = centreLinks.findByMentorIdAndCentreId(mentorId, centreId).orElse(null);
        if (link == null) { link = centreLinks.save(new MentorCentreLink(mentor, centre, role, since)); }
        else { link.setRole(role); link.setSince(since); }
        audit.record("LINK", "MENTOR_CENTRE", mentorId, null, Map.of("centreId", centreId), auth, httpRequest);
    }

    @Transactional
    public void unlinkCentre(Long mentorId, Long centreId, Authentication auth, HttpServletRequest request) {
        get(mentorId); centreLinks.findByMentorIdAndCentreId(mentorId, centreId).ifPresent(centreLinks::delete);
        audit.record("UNLINK", "MENTOR_CENTRE", mentorId, Map.of("centreId", centreId), null, auth, request);
    }

    public PageResponse<MentorDtos.Response> bySchool(Long schoolId, Pageable pageable) {
        if (!schools.existsById(schoolId)) throw new ResourceNotFoundException("School not found: " + schoolId);
        return page(schoolLinks.findMentorsBySchool(schoolId, pageable));
    }
    public PageResponse<MentorDtos.Response> byCentre(Long centreId, Pageable pageable) {
        if (!centres.existsById(centreId)) throw new ResourceNotFoundException("Centre not found: " + centreId);
        return page(centreLinks.findMentorsByCentre(centreId, pageable));
    }

    private PageResponse<MentorDtos.Response> page(Page<Mentor> page) {
        return new PageResponse<>(page.getContent().stream().map(mapper::toResponse).toList(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
    private MentorDtos.Response detailed(Mentor mentor) {
        List<MentorDtos.Summary> linkedSchools = schoolLinks.findByMentorId(mentor.getId()).stream()
                .map(x -> new MentorDtos.Summary(x.getSchool().getId(), x.getSchool().getDisplayName(),x.getRole(),x.getSince())).toList();
        List<MentorDtos.Summary> linkedCentres = centreLinks.findByMentorId(mentor.getId()).stream()
                .map(x -> new MentorDtos.Summary(x.getCentre().getId(), x.getCentre().getDisplayName(),x.getRole(),x.getSince())).toList();
        return mapper.toResponse(mentor, linkedSchools, linkedCentres);
    }
    private void checkDuplicate(String email) { mentors.findActiveByEmail(email, ContactStatus.ACTIVE).ifPresent(x -> { throw new DuplicateException(x.getId()); }); }
    private Mentor save(Mentor mentor) { try { return mentors.saveAndFlush(mentor); } catch (DataIntegrityViolationException ex) { throw new DuplicateException(null); } }
    private com.makebot.crm.user.User currentUser(Authentication auth) { return users.findByEmailIgnoreCase(auth.getName()).orElseThrow(() -> new ResourceNotFoundException("Logged-in user not found")); }
    private void apply(Mentor mentor, MentorDtos.Create r) { mentor.setFirstName(r.firstName().trim()); mentor.setLastName(r.lastName()); mentor.setEmail(r.email()); mentor.setPhone(r.phone()); mentor.setDesignation(r.designation()); mentor.setSpecialisation(r.specialisation()); mentor.setExperienceYears(r.experienceYears()); mentor.setCity(r.city()); mentor.setNotes(r.notes()); }
    private void apply(Mentor mentor, MentorDtos.Update r) { apply(mentor, new MentorDtos.Create(r.firstName(), r.lastName(), r.email(), r.phone(), r.designation(), r.specialisation(), r.experienceYears(), r.city(), r.notes(), null, null)); }
    private String displayName(String first, String last) { return (first.trim() + (last == null || last.isBlank() ? "" : " " + last.trim())).trim(); }
    private Map<String, Object> values(Mentor mentor) { return Map.of("id", mentor.getId(), "name", mentor.getDisplayName(), "email", mentor.getEmail(), "status", mentor.getStatus().name()); }
    private List<Long> safeIds(List<Long> ids) { return ids == null ? List.of() : ids.stream().filter(Objects::nonNull).distinct().toList(); }
}
