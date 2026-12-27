package com.makebot.crm.student;

import org.springframework.stereotype.Component;

@Component
public class StudentMapper {
    public StudentDtos.Response toResponse(Student student, java.util.List<StudentDtos.CentreLink> centres, java.util.List<String> warnings) {
        StudentDtos.SchoolSummary school = student.getSchool() == null ? null : new StudentDtos.SchoolSummary(student.getSchool().getId(), student.getSchool().getDisplayName());
        return new StudentDtos.Response(student.getId(), student.getFirstName(), student.getLastName(), student.getEmail(), student.getPhone(), student.getDateOfBirth(), student.getGender(), student.getGradeClass(), student.getParentName(), student.getParentEmail(), student.getParentPhone(), school, centres, student.getAddressLine(), student.getCity(), student.getState(), student.getNotes(), student.getStatus(), student.getVersion(), warnings);
    }
}
