package com.makebot.crm.school;
import com.makebot.crm.contact.Contact;
import jakarta.persistence.*;
@Entity @Table(name="schools") @DiscriminatorValue("SCHOOL") @PrimaryKeyJoinColumn(name="contact_id")
public class School extends Contact { @Column(length=100) private String board; @Column(length=255) private String website; public String getBoard(){return board;} public void setBoard(String v){board=v;} public String getWebsite(){return website;} public void setWebsite(String v){website=v;} }
