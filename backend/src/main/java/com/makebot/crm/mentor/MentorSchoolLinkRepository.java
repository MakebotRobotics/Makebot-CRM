package com.makebot.crm.mentor;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MentorSchoolLinkRepository extends JpaRepository<MentorSchoolLink, MentorSchoolLinkId> {
    Optional<MentorSchoolLink> findByMentorIdAndSchoolId(Long mentorId, Long schoolId);
    List<MentorSchoolLink> findByMentorId(Long mentorId);
    @Query("select l.mentor from MentorSchoolLink l where l.school.id=:schoolId")
    Page<Mentor> findMentorsBySchool(@Param("schoolId") Long schoolId, Pageable pageable);
}
