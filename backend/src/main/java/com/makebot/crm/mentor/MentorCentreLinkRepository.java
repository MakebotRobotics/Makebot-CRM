package com.makebot.crm.mentor;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MentorCentreLinkRepository extends JpaRepository<MentorCentreLink, MentorCentreLinkId> {
    Optional<MentorCentreLink> findByMentorIdAndCentreId(Long mentorId, Long centreId);
    List<MentorCentreLink> findByMentorId(Long mentorId);
    @Query("select l.mentor from MentorCentreLink l where l.centre.id=:centreId")
    Page<Mentor> findMentorsByCentre(@Param("centreId") Long centreId, Pageable pageable);
}
