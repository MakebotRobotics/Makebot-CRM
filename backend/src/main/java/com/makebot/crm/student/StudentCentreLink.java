package com.makebot.crm.student;

import com.makebot.crm.centre.Centre;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

@Entity @Table(name = "student_centres")
public class StudentCentreLink {
    @EmbeddedId private StudentCentreLinkId id;
    @MapsId("studentId") @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "student_id", nullable = false) private Student student;
    @MapsId("centreId") @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "centre_id", nullable = false) private Centre centre;
    @Column(name = "is_primary", nullable = false) private boolean primary;
    @Column(name = "joined_on") private LocalDate joinedOn;
    @Column(name = "left_on") private LocalDate leftOn;
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false) private Instant createdAt;
    protected StudentCentreLink() {}
    public StudentCentreLink(Student student, Centre centre, boolean primary, LocalDate joinedOn, LocalDate leftOn) { this.student = student; this.centre = centre; this.id = new StudentCentreLinkId(student.getId(), centre.getId()); this.primary = primary; this.joinedOn = joinedOn; this.leftOn = leftOn; }
    public StudentCentreLinkId getId() { return id; }
    public Student getStudent() { return student; }
    public Centre getCentre() { return centre; }
    public boolean isPrimary() { return primary; }
    public void setPrimary(boolean value) { primary = value; }
    public LocalDate getJoinedOn() { return joinedOn; }
    public void setJoinedOn(LocalDate value) { joinedOn = value; }
    public LocalDate getLeftOn() { return leftOn; }
    public void setLeftOn(LocalDate value) { leftOn = value; }
}
