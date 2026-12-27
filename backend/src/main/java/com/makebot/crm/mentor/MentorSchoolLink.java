package com.makebot.crm.mentor;

import com.makebot.crm.school.School;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity
@Table(name = "mentor_schools")
public class MentorSchoolLink {
    @EmbeddedId
    private MentorSchoolLinkId id;
    @MapsId("mentorId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "mentor_id", nullable = false)
    private Mentor mentor;
    @MapsId("schoolId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "school_id", nullable = false)
    private School school;
    @Column(length = 100) private String role;
    private LocalDate since;
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private java.time.Instant createdAt;

    protected MentorSchoolLink() {}
    public MentorSchoolLink(Mentor mentor, School school, String role, LocalDate since) {
        this.mentor = mentor; this.school = school; this.id = new MentorSchoolLinkId(mentor.getId(), school.getId());
        this.role = role; this.since = since;
    }
    public MentorSchoolLinkId getId() { return id; }
    public Mentor getMentor() { return mentor; }
    public School getSchool() { return school; }
    public String getRole() { return role; }
    public void setRole(String value) { role = value; }
    public LocalDate getSince() { return since; }
    public void setSince(LocalDate value) { since = value; }
}
