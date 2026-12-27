package com.makebot.crm.mentor;

import com.makebot.crm.contact.Contact;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "mentors")
@DiscriminatorValue("MENTOR")
@PrimaryKeyJoinColumn(name = "contact_id")
public class Mentor extends Contact {
    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;
    @Column(name = "last_name", length = 100)
    private String lastName;
    @Column(length = 100)
    private String designation;
    @Column(length = 150)
    private String specialisation;
    @Column(name = "experience_years", precision = 4, scale = 1)
    private BigDecimal experienceYears;

    @OneToMany(mappedBy = "mentor")
    private Set<MentorSchoolLink> schoolLinks = new HashSet<>();
    @OneToMany(mappedBy = "mentor")
    private Set<MentorCentreLink> centreLinks = new HashSet<>();

    public String getFirstName() { return firstName; }
    public void setFirstName(String value) { firstName = value; }
    public String getLastName() { return lastName; }
    public void setLastName(String value) { lastName = value; }
    public String getDesignation() { return designation; }
    public void setDesignation(String value) { designation = value; }
    public String getSpecialisation() { return specialisation; }
    public void setSpecialisation(String value) { specialisation = value; }
    public BigDecimal getExperienceYears() { return experienceYears; }
    public void setExperienceYears(BigDecimal value) { experienceYears = value; }
}
