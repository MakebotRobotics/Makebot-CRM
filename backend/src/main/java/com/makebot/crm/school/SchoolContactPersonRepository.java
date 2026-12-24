package com.makebot.crm.school;
import java.util.List; import org.springframework.data.jpa.repository.JpaRepository;
public interface SchoolContactPersonRepository extends JpaRepository<SchoolContactPerson,Long>{List<SchoolContactPerson> findBySchoolOrderById(School school);}
