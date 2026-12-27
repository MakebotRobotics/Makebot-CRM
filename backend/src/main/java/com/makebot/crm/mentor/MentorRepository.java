package com.makebot.crm.mentor;

import com.makebot.crm.contact.ContactStatus;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MentorRepository extends JpaRepository<Mentor, Long>, JpaSpecificationExecutor<Mentor> {
    @Query("select m from Mentor m where lower(m.email)=lower(:email) and m.status=:status")
    Optional<Mentor> findActiveByEmail(@Param("email") String email, @Param("status") ContactStatus status);
}
