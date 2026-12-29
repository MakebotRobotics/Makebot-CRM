package com.makebot.crm.centre;
import com.makebot.crm.contact.Contact; import jakarta.persistence.*;
@Entity @Table(name="centres") @DiscriminatorValue("CENTRE") @PrimaryKeyJoinColumn(name="contact_id")
public class Centre extends Contact {
 @ManyToOne @JoinColumn(name="franchisee_id") private com.makebot.crm.franchisee.Franchisee franchisee;
 public com.makebot.crm.franchisee.Franchisee getFranchisee(){return franchisee;}
 public void setFranchisee(com.makebot.crm.franchisee.Franchisee f){franchisee=f;}
  @Column(name="centre_type",length=100) private String centreType; @Column(name="manager_name",length=150) private String managerName; public String getCentreType(){return centreType;} public void setCentreType(String v){centreType=v;} public String getManagerName(){return managerName;} public void setManagerName(String v){managerName=v;} }
