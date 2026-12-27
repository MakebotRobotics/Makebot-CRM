package com.makebot.crm.student;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudentCentreLinkRepository extends JpaRepository<StudentCentreLink, StudentCentreLinkId> {
    Optional<StudentCentreLink> findByStudentIdAndCentreId(Long studentId, Long centreId);
    List<StudentCentreLink> findByStudentId(Long studentId);
    @Query("select l from StudentCentreLink l where l.student.id=:studentId and l.primary=true")
    List<StudentCentreLink> findPrimaryByStudentId(@Param("studentId") Long studentId);
    @Query("select l.student from StudentCentreLink l where l.centre.id=:centreId")
    Page<Student> findStudentsByCentre(@Param("centreId") Long centreId, Pageable pageable);
}
