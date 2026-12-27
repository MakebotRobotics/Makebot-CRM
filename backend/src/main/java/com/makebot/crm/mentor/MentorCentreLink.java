package com.makebot.crm.mentor;

import com.makebot.crm.centre.Centre;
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
@Table(name = "mentor_centres")
public class MentorCentreLink {
    @EmbeddedId
    private MentorCentreLinkId id;
    @MapsId("mentorId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "mentor_id", nullable = false)
    private Mentor mentor;
    @MapsId("centreId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "centre_id", nullable = false)
    private Centre centre;
    @Column(length = 100) private String role;
    private LocalDate since;
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private java.time.Instant createdAt;

    protected MentorCentreLink() {}
    public MentorCentreLink(Mentor mentor, Centre centre, String role, LocalDate since) {
        this.mentor = mentor; this.centre = centre; this.id = new MentorCentreLinkId(mentor.getId(), centre.getId());
        this.role = role; this.since = since;
    }
    public MentorCentreLinkId getId() { return id; }
    public Mentor getMentor() { return mentor; }
    public Centre getCentre() { return centre; }
    public String getRole() { return role; }
    public void setRole(String value) { role = value; }
    public LocalDate getSince() { return since; }
    public void setSince(LocalDate value) { since = value; }
}
