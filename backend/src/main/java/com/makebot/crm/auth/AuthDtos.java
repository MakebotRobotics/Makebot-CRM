package com.makebot.crm.auth;

import com.makebot.crm.user.Role;
import jakarta.validation.constraints.*;

public final class AuthDtos {
    private AuthDtos() {}
    public record LoginRequest(@Email @NotBlank String email, @NotBlank String password) {}
    public record UserResponse(Long id, String email, String fullName, Role role, boolean enabled) {}
    public record LoginResponse(String accessToken, UserResponse user) {}
    public record CreateUserRequest(@Email @NotBlank String email, @NotBlank @Size(min = 8) String password, @NotBlank String fullName, @NotNull Role role) {}
    public record UpdateUserRequest(@Email String email, String fullName) {}
    public record RoleRequest(@NotNull Role role) {}
    public record EnabledRequest(boolean enabled) {}
    public record ResetPasswordRequest(@NotBlank @Size(min = 8) String password) {}
}
