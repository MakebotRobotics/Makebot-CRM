package com.makebot.crm.school;
import jakarta.persistence.*; import java.time.Instant;
@Entity @Table(name="school_contact_persons")
public class SchoolContactPerson {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="school_id") private School school;
 @Column(nullable=false) private String name; private String designation; private String email; private String phone;
 @Column(name="is_primary",nullable=false) private boolean primary;
 @Column(name="created_at",nullable=false,insertable=false,updatable=false) private Instant createdAt; @Column(name="updated_at",nullable=false,insertable=false,updatable=false) private Instant updatedAt;
 protected SchoolContactPerson(){} public SchoolContactPerson(School s,String n,String d,String e,String p,boolean primary){school=s;name=n;designation=d;email=e;phone=p;this.primary=primary;}
 public Long getId(){return id;} public School getSchool(){return school;} public String getName(){return name;} public void setName(String v){name=v;} public String getDesignation(){return designation;} public void setDesignation(String v){designation=v;} public String getEmail(){return email;} public void setEmail(String v){email=v;} public String getPhone(){return phone;} public void setPhone(String v){phone=v;} public boolean isPrimary(){return primary;} public void setPrimary(boolean v){primary=v;}
}
