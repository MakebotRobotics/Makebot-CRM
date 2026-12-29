package com.makebot.crm.mentor;

import com.makebot.crm.contact.ContactStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class MentorDtos {
    private MentorDtos() {}
    @Schema(name = "MentorCreateRequest") public record Create(
            @NotBlank @Size(max = 100) String firstName,
            @Size(max = 100) String lastName,
            @NotBlank @Email @Size(max = 255) String email,
            @Size(max = 30) String phone,
            @Size(max = 100) String designation,
            @Size(max = 150) String specialisation,
            @DecimalMin("0") BigDecimal experienceYears,
            @Size(max = 100) String city,
            @Size(max = 2000) String notes,
            List<Long> schoolIds,
            List<Long> centreIds) {}

    @Schema(name = "MentorUpdateRequest") public record Update(
            @NotBlank @Size(max = 100) String firstName,
            @Size(max = 100) String lastName,
            @NotBlank @Email @Size(max = 255) String email,
            @Size(max = 30) String phone,
            @Size(max = 100) String designation,
            @Size(max = 150) String specialisation,
            @DecimalMin("0") BigDecimal experienceYears,
            @Size(max = 100) String city,
            @Size(max = 2000) String notes,
            @NotNull Long version) {}

    public record LinkRequest(@Size(max = 100) String role, LocalDate since) {}
    public record Summary(Long id, String name, String role, LocalDate since) {}
    @Schema(name = "MentorResponse") public record Response(Long id, String firstName, String lastName, String email, String phone,
                           String designation, String specialisation, BigDecimal experienceYears,
                           String city, String notes, ContactStatus status, Long version,
                           List<Summary> schools, List<Summary> centres) {}
}
