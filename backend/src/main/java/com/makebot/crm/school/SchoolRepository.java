package com.makebot.crm.school;
import org.springframework.data.jpa.repository.*; import com.makebot.crm.contact.ContactStatus; import java.util.Optional; import org.springframework.data.repository.query.Param;
public interface SchoolRepository extends JpaRepository<School,Long>,JpaSpecificationExecutor<School>{
 @Query("select s from School s where lower(s.displayName)=lower(:name) and lower(coalesce(s.city,''))=lower(coalesce(:city,'')) and s.status=:status") Optional<School> findDuplicate(@Param("name") String name,@Param("city") String city,@Param("status") ContactStatus status);
}
