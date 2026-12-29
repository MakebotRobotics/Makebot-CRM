package com.makebot.crm.crm;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CrmTagRepository extends JpaRepository<CrmTag, Long> {
    @Query("SELECT t FROM CrmTag t ORDER BY lower(t.name)")
    List<CrmTag> findAllOrderByName();

    @Query("SELECT t FROM CrmTag t WHERE lower(t.name) = lower(:name)")
    Optional<CrmTag> findByNameIgnoreCase(@Param("name") String name);
}
