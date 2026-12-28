package com.makebot.crm.student;

import com.makebot.crm.contact.ContactStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

public final class StudentDtos {
    private StudentDtos() {}
    public record CentreInput(@NotNull Long centreId, boolean primary, LocalDate joinedOn, LocalDate leftOn) {}
    public record CentreLinkRequest(boolean primary, LocalDate joinedOn, LocalDate leftOn) {}
    @Schema(name = "StudentCreateRequest") public record Create(@NotBlank @Size(max = 100) String firstName, @Size(max = 100) String lastName,
                         @Email @Size(max = 255) String email, @Size(max = 30) String phone,
                         @PastOrPresent LocalDate dateOfBirth, StudentGender gender,
                         @Size(max = 30) String gradeClass, @Size(max = 150) String parentName,
                         @Email @Size(max = 255) String parentEmail, @Size(max = 30) String parentPhone,
                         Long schoolId, @Size(max = 500) String address, @Size(max = 100) String city,
                         @Size(max = 100) String state, @Size(max = 2000) String notes,
                         @Valid List<CentreInput> centres) {}
    @Schema(name = "StudentUpdateRequest") public record Update(@NotBlank @Size(max = 100) String firstName, @Size(max = 100) String lastName,
                         @Email @Size(max = 255) String email, @Size(max = 30) String phone,
                         @PastOrPresent LocalDate dateOfBirth, StudentGender gender,
                         @Size(max = 30) String gradeClass, @Size(max = 150) String parentName,
                         @Email @Size(max = 255) String parentEmail, @Size(max = 30) String parentPhone,
                         Long schoolId, @Size(max = 500) String address, @Size(max = 100) String city,
                         @Size(max = 100) String state, @Size(max = 2000) String notes, @NotNull Long version) {}
    public record CentreLink(Long centreId, String name, boolean primary, LocalDate joinedOn, LocalDate leftOn) {}
    public record SchoolSummary(Long id, String name) {}
    @Schema(name = "StudentResponse") public record Response(Long id, String firstName, String lastName, String email, String phone,
                           LocalDate dateOfBirth, StudentGender gender, String gradeClass, String parentName,
                           String parentEmail, String parentPhone, SchoolSummary school, List<CentreLink> centres,
                           String address, String city, String state, String notes, ContactStatus status,
                           Long version, List<String> warnings) {}
    public record DuplicateResponse(List<Response> hardMatches, List<Response> softMatches) {}
}
