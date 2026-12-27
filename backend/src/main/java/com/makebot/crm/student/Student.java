package com.makebot.crm.student;

import com.makebot.crm.contact.Contact;
import com.makebot.crm.school.School;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "students")
@DiscriminatorValue("STUDENT")
@PrimaryKeyJoinColumn(name = "contact_id")
public class Student extends Contact {
    @Column(name = "first_name", nullable = false, length = 100) private String firstName;
    @Column(name = "last_name", length = 100) private String lastName;
    @Column(name = "date_of_birth") private LocalDate dateOfBirth;
    @Enumerated(EnumType.STRING) @Column(length = 20) private StudentGender gender;
    @Column(name = "grade_class", length = 30) private String gradeClass;
    @Column(name = "parent_name", length = 150) private String parentName;
    @Column(name = "parent_email", length = 255) private String parentEmail;
    @Column(name = "parent_phone", length = 30) private String parentPhone;
    @ManyToOne @JoinColumn(name = "school_id") private School school;
    @OneToMany(mappedBy = "student") private Set<StudentCentreLink> centreLinks = new HashSet<>();

    public String getFirstName() { return firstName; }
    public void setFirstName(String value) { firstName = value; }
    public String getLastName() { return lastName; }
    public void setLastName(String value) { lastName = value; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public void setDateOfBirth(LocalDate value) { dateOfBirth = value; }
    public StudentGender getGender() { return gender; }
    public void setGender(StudentGender value) { gender = value; }
    public String getGradeClass() { return gradeClass; }
    public void setGradeClass(String value) { gradeClass = value; }
    public String getParentName() { return parentName; }
    public void setParentName(String value) { parentName = value; }
    public String getParentEmail() { return parentEmail; }
    public void setParentEmail(String value) { parentEmail = value; }
    public String getParentPhone() { return parentPhone; }
    public void setParentPhone(String value) { parentPhone = value; }
    public School getSchool() { return school; }
    public void setSchool(School value) { school = value; }
}
