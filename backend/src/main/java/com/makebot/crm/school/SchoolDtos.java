package com.makebot.crm.school;
import jakarta.validation.constraints.*; import java.util.Map; import com.makebot.crm.contact.ContactStatus; import io.swagger.v3.oas.annotations.media.Schema;
public final class SchoolDtos { private SchoolDtos(){}
 @Schema(name="SchoolCreateRequest") public record Create(@NotBlank @Size(max=255) String name,@Size(max=100) String board,@Email String email,@Size(max=30) String phone,@Size(max=500) String address,@Size(max=100) String city,@Size(max=100) String state,@Pattern(regexp="\\d{6}") String pinCode,@Size(max=255) String website,@Size(max=2000) String notes,Map<String,Object> customFields){}
 @Schema(name="SchoolUpdateRequest") public record Update(@NotBlank @Size(max=255) String name,@Size(max=100) String board,@Email String email,@Size(max=30) String phone,@Size(max=500) String address,@Size(max=100) String city,@Size(max=100) String state,@Pattern(regexp="\\d{6}") String pinCode,@Size(max=255) String website,@Size(max=2000) String notes,Map<String,Object> customFields,@NotNull Long version){}
 @Schema(name="SchoolResponse") public record Response(Long id,String name,String board,String email,String phone,String address,String city,String state,String pinCode,String website,String notes,ContactStatus status,Long version){}
 public record PersonCreate(@NotBlank @Size(max=150) String name,@Size(max=100) String designation,@Email String email,@Size(max=30) String phone,boolean primary){}
 public record PersonResponse(Long id,String name,String designation,String email,String phone,boolean primary){}
}
