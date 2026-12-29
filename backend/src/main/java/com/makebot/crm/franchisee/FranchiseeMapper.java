package com.makebot.crm.franchisee;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

@Component
public class FranchiseeMapper { public FranchiseeDtos.Response toResponse(Franchisee c){return new FranchiseeDtos.Response(c.getId(),c.getDisplayName(),c.getEmail(),c.getPhone(),c.getAddressLine(),c.getCity(),c.getState(),c.getPostalCode(),c.getLegalEntityName(),c.getOwnerName(),c.getFranchiseCode(),c.getTerritory(),c.getGstin(),c.getPan(),c.getOnboardingDate(),c.getAgreementStartDate(),c.getAgreementEndDate(),c.getFranchiseTier(),c.getNotes(),c.getStatus(),c.getVersion());} }
