package com.makebot.crm.crm;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContactActivityRepository extends JpaRepository<ContactActivity, Long> {
    @Query("SELECT a FROM ContactActivity a JOIN FETCH a.createdBy WHERE a.contactId = :contactId ORDER BY a.occurredAt DESC, a.id DESC")
    List<ContactActivity> findByContactIdOrderByOccurredAtDesc(@Param("contactId") Long contactId);
}
