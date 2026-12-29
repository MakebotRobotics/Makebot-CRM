package com.makebot.crm.centre;
import jakarta.validation.constraints.*; import java.util.Map; import com.makebot.crm.contact.ContactStatus; import io.swagger.v3.oas.annotations.media.Schema;
public final class CentreDtos { private CentreDtos(){}
 @Schema(name="CentreCreateRequest") public record Create(@NotBlank @Size(max=255) String name,@Size(max=100) String centreType,@Email String email,@Size(max=30) String phone,@Size(max=500) String address,@Size(max=100) String city,@Size(max=100) String state,@Pattern(regexp="\\d{6}") String pinCode,@Size(max=150) String managerName,@Size(max=2000) String notes,Long franchiseeId,Map<String,Object> customFields){}
 @Schema(name="CentreUpdateRequest") public record Update(@NotBlank @Size(max=255) String name,@Size(max=100) String centreType,@Email String email,@Size(max=30) String phone,@Size(max=500) String address,@Size(max=100) String city,@Size(max=100) String state,@Pattern(regexp="\\d{6}") String pinCode,@Size(max=150) String managerName,@Size(max=2000) String notes,Long franchiseeId,Map<String,Object> customFields,@NotNull Long version){}
 @Schema(name="CentreResponse") public record Response(Long id,String name,String centreType,String email,String phone,String address,String city,String state,String pinCode,String managerName,String notes,Long franchiseeId,String franchiseeName,ContactStatus status,Long version){}
}
