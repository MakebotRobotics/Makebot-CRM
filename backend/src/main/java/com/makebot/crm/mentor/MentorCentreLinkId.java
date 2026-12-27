package com.makebot.crm.mentor;

import jakarta.persistence.Embeddable;
import java.io.Serializable;

@Embeddable
public class MentorCentreLinkId implements Serializable {
    private Long mentorId;
    private Long centreId;

    public MentorCentreLinkId() {}
    public MentorCentreLinkId(Long mentorId, Long centreId) { this.mentorId = mentorId; this.centreId = centreId; }
    public Long getMentorId() { return mentorId; }
    public Long getCentreId() { return centreId; }
    @Override public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof MentorCentreLinkId id)) return false;
        return java.util.Objects.equals(mentorId, id.mentorId) && java.util.Objects.equals(centreId, id.centreId);
    }
    @Override public int hashCode() { return java.util.Objects.hash(mentorId, centreId); }
}
