package com.makebot.crm.franchisee;
import java.time.LocalDate;
import com.makebot.crm.contact.Contact; import jakarta.persistence.*;
@Entity @Table(name="franchisees") @DiscriminatorValue("FRANCHISEE") @PrimaryKeyJoinColumn(name="contact_id")
public class Franchisee extends Contact {
    private String legalEntityName;
    private String ownerName;
    private String franchiseCode;
    private String territory;
    private String gstin;
    private String pan;
    private LocalDate onboardingDate;
    private LocalDate agreementStartDate;
    private LocalDate agreementEndDate;
    private String franchiseTier;
    public String getLegalEntityName(){return legalEntityName;}
    public void setLegalEntityName(String value){legalEntityName=value;}
    public String getOwnerName(){return ownerName;}
    public void setOwnerName(String value){ownerName=value;}
    public String getFranchiseCode(){return franchiseCode;}
    public void setFranchiseCode(String value){franchiseCode=value;}
    public String getTerritory(){return territory;}
    public void setTerritory(String value){territory=value;}
    public String getGstin(){return gstin;}
    public void setGstin(String value){gstin=value;}
    public String getPan(){return pan;}
    public void setPan(String value){pan=value;}
    public LocalDate getOnboardingDate(){return onboardingDate;}
    public void setOnboardingDate(LocalDate value){onboardingDate=value;}
    public LocalDate getAgreementStartDate(){return agreementStartDate;}
    public void setAgreementStartDate(LocalDate value){agreementStartDate=value;}
    public LocalDate getAgreementEndDate(){return agreementEndDate;}
    public void setAgreementEndDate(LocalDate value){agreementEndDate=value;}
    public String getFranchiseTier(){return franchiseTier;}
    public void setFranchiseTier(String value){franchiseTier=value;}
}
