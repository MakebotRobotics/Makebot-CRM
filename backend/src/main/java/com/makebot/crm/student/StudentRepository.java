package com.makebot.crm.student;

import com.makebot.crm.contact.ContactStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudentRepository extends JpaRepository<Student, Long>, JpaSpecificationExecutor<Student> {
    @Query("select s from Student s where lower(s.email)=lower(:email) and s.status=:status")
    Optional<Student> findActiveByEmail(@Param("email") String email, @Param("status") ContactStatus status);
    @Query("select s from Student s where lower(s.firstName)=lower(:firstName) and lower(coalesce(s.lastName,''))=lower(coalesce(:lastName,'')) and s.dateOfBirth=:dob and s.status=:status")
    List<Student> findSoftDuplicates(@Param("firstName") String firstName, @Param("lastName") String lastName, @Param("dob") LocalDate dob, @Param("status") ContactStatus status);
}
