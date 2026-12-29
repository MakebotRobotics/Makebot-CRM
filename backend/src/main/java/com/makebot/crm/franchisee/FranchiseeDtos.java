package com.makebot.crm.franchisee;
import java.time.LocalDate;
import jakarta.validation.constraints.*; import java.util.Map; import com.makebot.crm.contact.ContactStatus; import io.swagger.v3.oas.annotations.media.Schema;
public final class FranchiseeDtos { private FranchiseeDtos(){}
 @Schema(name="FranchiseeCreateRequest") public record Create(@NotBlank @Size(max=255) String name,@Email String email,@Size(max=30) String phone,@Size(max=500) String address,@Size(max=100) String city,@Size(max=100) String state,@Pattern(regexp="\\d{6}") String pinCode,@Size(max=255) String legalEntityName,
        @Size(max=150) String ownerName,
        @Size(max=50) String franchiseCode,
        @Size(max=150) String territory,
        @Size(min=15,max=15) String gstin,
        @Size(min=10,max=10) String pan,
        LocalDate onboardingDate,
        LocalDate agreementStartDate,
        LocalDate agreementEndDate,
        @Size(max=20) @Pattern(regexp="STANDARD|MASTER|FOFO|FOCO") String franchiseTier,@Size(max=2000) String notes,Map<String,Object> customFields){}
 @Schema(name="FranchiseeUpdateRequest") public record Update(@NotBlank @Size(max=255) String name,@Email String email,@Size(max=30) String phone,@Size(max=500) String address,@Size(max=100) String city,@Size(max=100) String state,@Pattern(regexp="\\d{6}") String pinCode,@Size(max=255) String legalEntityName,
        @Size(max=150) String ownerName,
        @Size(max=50) String franchiseCode,
        @Size(max=150) String territory,
        @Size(min=15,max=15) String gstin,
        @Size(min=10,max=10) String pan,
        LocalDate onboardingDate,
        LocalDate agreementStartDate,
        LocalDate agreementEndDate,
        @Size(max=20) @Pattern(regexp="STANDARD|MASTER|FOFO|FOCO") String franchiseTier,@Size(max=2000) String notes,Map<String,Object> customFields,@NotNull Long version){}
 @Schema(name="FranchiseeResponse") public record Response(Long id,String name,String email,String phone,String address,String city,String state,String pinCode,String legalEntityName, String ownerName, String franchiseCode, String territory, String gstin, String pan, LocalDate onboardingDate, LocalDate agreementStartDate, LocalDate agreementEndDate, String franchiseTier,String notes,ContactStatus status,Long version){}
}
