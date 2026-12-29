package com.makebot.crm.crm;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CrmTaskRepository extends JpaRepository<CrmTask, Long> {
    @Query("""
        SELECT t FROM CrmTask t
        JOIN FETCH t.assignedTo
        JOIN FETCH t.createdBy
        WHERE (:assignedTo IS NULL OR t.assignedTo.id = :assignedTo)
          AND (:status IS NULL OR t.status = :status)
          AND (:contactId IS NULL OR t.contactId = :contactId)
          AND (:overdue = false OR (t.status = 'OPEN' AND t.dueDate < :today))
        ORDER BY t.dueDate ASC, t.id DESC
        """)
    List<CrmTask> findFiltered(
            @Param("assignedTo") Long assignedTo,
            @Param("status") String status,
            @Param("contactId") Long contactId,
            @Param("overdue") boolean overdue,
            @Param("today") LocalDate today);
}
