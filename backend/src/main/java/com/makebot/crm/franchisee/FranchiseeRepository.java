package com.makebot.crm.franchisee;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.*; import com.makebot.crm.contact.ContactStatus; import java.util.Optional; import org.springframework.data.repository.query.Param;
public interface FranchiseeRepository extends JpaRepository<Franchisee,Long>,JpaSpecificationExecutor<Franchisee>{@Query("select c from Franchisee c where (lower(c.displayName)=lower(:name) and lower(coalesce(c.city,''))=lower(coalesce(cast(:city as string),'')) or lower(c.franchiseCode)=lower(cast(:code as string))) and c.status=:status") java.util.List<Franchisee> findDuplicate(@Param("name") String name,@Param("city") String city,@Param("code") String code,@Param("status") ContactStatus status);}
