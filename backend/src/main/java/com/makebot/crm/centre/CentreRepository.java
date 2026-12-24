package com.makebot.crm.centre;
import org.springframework.data.jpa.repository.*; import com.makebot.crm.contact.ContactStatus; import java.util.Optional; import org.springframework.data.repository.query.Param;
public interface CentreRepository extends JpaRepository<Centre,Long>,JpaSpecificationExecutor<Centre>{@Query("select c from Centre c where lower(c.displayName)=lower(:name) and lower(coalesce(c.city,''))=lower(coalesce(:city,'')) and c.status=:status") Optional<Centre> findDuplicate(@Param("name") String name,@Param("city") String city,@Param("status") ContactStatus status);}
