package com.makebot.crm.auth;
import com.makebot.crm.user.UserRepository;
import jakarta.validation.Valid; import jakarta.servlet.http.*;
import org.springframework.security.core.Authentication; import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService service; private final UserRepository users;
    public AuthController(AuthService service, UserRepository users) { this.service=service; this.users=users; }
    @PostMapping("/login") public AuthDtos.LoginResponse login(@Valid @RequestBody AuthDtos.LoginRequest r,HttpServletRequest q,HttpServletResponse s){return service.login(r,q,s);}
    @PostMapping("/refresh") public AuthDtos.LoginResponse refresh(HttpServletRequest q,HttpServletResponse s){return service.refresh(q,s);}
    @PostMapping("/logout") public void logout(HttpServletRequest q,HttpServletResponse s){service.logout(q,s);}
    @GetMapping("/me") public AuthDtos.UserResponse me(Authentication a){return AuthService.view(users.findByEmailIgnoreCase(a.getName()).orElseThrow());}
}
