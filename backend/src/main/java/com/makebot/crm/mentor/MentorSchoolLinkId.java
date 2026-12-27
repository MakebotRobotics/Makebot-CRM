package com.makebot.crm.mentor;

import jakarta.persistence.Embeddable;
import java.io.Serializable;

@Embeddable
public class MentorSchoolLinkId implements Serializable {
    private Long mentorId;
    private Long schoolId;

    public MentorSchoolLinkId() {}
    public MentorSchoolLinkId(Long mentorId, Long schoolId) { this.mentorId = mentorId; this.schoolId = schoolId; }
    public Long getMentorId() { return mentorId; }
    public Long getSchoolId() { return schoolId; }
    @Override public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof MentorSchoolLinkId id)) return false;
        return java.util.Objects.equals(mentorId, id.mentorId) && java.util.Objects.equals(schoolId, id.schoolId);
    }
    @Override public int hashCode() { return java.util.Objects.hash(mentorId, schoolId); }
}
