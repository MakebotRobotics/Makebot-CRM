package com.makebot.crm.user;
import com.makebot.crm.auth.AuthDtos; import jakarta.validation.Valid; import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize; import org.springframework.security.crypto.password.PasswordEncoder; import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/users") @PreAuthorize("hasRole('ADMIN')")
public class UserController {
 private final UserRepository users; private final PasswordEncoder encoder;
 public UserController(UserRepository users,PasswordEncoder encoder){this.users=users;this.encoder=encoder;}
 @GetMapping public List<AuthDtos.UserResponse> all(){return users.findAll().stream().map(com.makebot.crm.auth.AuthService::view).toList();}
 @PostMapping public AuthDtos.UserResponse create(@Valid @RequestBody AuthDtos.CreateUserRequest r){if(users.findByEmailIgnoreCase(r.email()).isPresent())throw new IllegalArgumentException("Email already exists");return com.makebot.crm.auth.AuthService.view(users.save(new User(r.email().trim().toLowerCase(),encoder.encode(r.password()),r.fullName(),r.role())));}
 @PutMapping("/{id}") public AuthDtos.UserResponse update(@PathVariable Long id,@Valid @RequestBody AuthDtos.UpdateUserRequest r){User u=get(id);if(r.email()!=null)u.setEmail(r.email().trim().toLowerCase());if(r.fullName()!=null)u.setFullName(r.fullName());return com.makebot.crm.auth.AuthService.view(users.save(u));}
 @PatchMapping("/{id}/role") public AuthDtos.UserResponse role(@PathVariable Long id,@Valid @RequestBody AuthDtos.RoleRequest r){User u=get(id);u.setRole(r.role());return com.makebot.crm.auth.AuthService.view(users.save(u));}
 @PatchMapping("/{id}/enabled") public AuthDtos.UserResponse enabled(@PathVariable Long id,@RequestBody AuthDtos.EnabledRequest r){User u=get(id);u.setEnabled(r.enabled());return com.makebot.crm.auth.AuthService.view(users.save(u));}
 @PostMapping("/{id}/reset-password") public void reset(@PathVariable Long id,@Valid @RequestBody AuthDtos.ResetPasswordRequest r){User u=get(id);u.setPasswordHash(encoder.encode(r.password()));users.save(u);}
 private User get(Long id){return users.findById(id).orElseThrow(()->new IllegalArgumentException("User not found"));}
}
