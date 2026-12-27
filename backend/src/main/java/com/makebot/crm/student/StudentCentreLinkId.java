package com.makebot.crm.student;

import jakarta.persistence.Embeddable;
import java.io.Serializable;

@Embeddable
public class StudentCentreLinkId implements Serializable {
    private Long studentId;
    private Long centreId;
    public StudentCentreLinkId() {}
    public StudentCentreLinkId(Long studentId, Long centreId) { this.studentId = studentId; this.centreId = centreId; }
    public Long getStudentId() { return studentId; }
    public Long getCentreId() { return centreId; }
    @Override public boolean equals(Object other) { if (this == other) return true; if (!(other instanceof StudentCentreLinkId id)) return false; return java.util.Objects.equals(studentId, id.studentId) && java.util.Objects.equals(centreId, id.centreId); }
    @Override public int hashCode() { return java.util.Objects.hash(studentId, centreId); }
}
