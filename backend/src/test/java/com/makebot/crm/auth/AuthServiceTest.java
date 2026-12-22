package com.makebot.crm.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import com.makebot.crm.security.JwtService;
import com.makebot.crm.user.*;
import jakarta.servlet.http.*;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.springframework.security.authentication.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@ExtendWith(org.mockito.junit.jupiter.MockitoExtension.class)
class AuthServiceTest {
 @Mock UserRepository users; @Mock RefreshTokenRepository refreshTokens; @Mock AuthenticationManager authentication; @Mock JwtService jwt;
 @Mock HttpServletRequest request; @Mock HttpServletResponse response;
 @Test void loginSuccessReturnsAccessTokenAndSetsCookie(){
  User u=new User("admin@test.com","hash","Admin",Role.ADMIN); when(users.findByEmailIgnoreCase("admin@test.com")).thenReturn(Optional.of(u)); when(jwt.create(u)).thenReturn("access"); when(refreshTokens.save(any())).thenAnswer(i->i.getArgument(0));
  var result=new AuthService(users,refreshTokens,authentication,new BCryptPasswordEncoder(),jwt).login(new AuthDtos.LoginRequest("admin@test.com","password"),request,response);
  assertThat(result.accessToken()).isEqualTo("access"); verify(authentication).authenticate(any()); verify(response).addHeader(eq("Set-Cookie"),contains("refresh_token"));
 }
 @Test void loginFailureComesFromAuthenticationManager(){
  doThrow(new BadCredentialsException("bad")).when(authentication).authenticate(any());
  org.assertj.core.api.Assertions.assertThatThrownBy(()->new AuthService(users,refreshTokens,authentication,new BCryptPasswordEncoder(),jwt).login(new AuthDtos.LoginRequest("a@b.com","bad"),request,response)).isInstanceOf(BadCredentialsException.class);
 }
 @Test void refreshTokenHashIsSha256(){ assertThat(AuthService.hash("abc")).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"); }
 @Test void refreshRotatesTheStoredToken(){
  User u=new User("admin@test.com","hash","Admin",Role.ADMIN); RefreshToken old=new RefreshToken(u,AuthService.hash("old"),Instant.now().plusSeconds(60),null,null);
  when(request.getCookies()).thenReturn(new Cookie[]{new Cookie("refresh_token","old")}); when(refreshTokens.findByTokenHash(AuthService.hash("old"))).thenReturn(Optional.of(old)); when(refreshTokens.save(any())).thenAnswer(i->i.getArgument(0)); when(jwt.create(u)).thenReturn("new-access");
  new AuthService(users,refreshTokens,authentication,new BCryptPasswordEncoder(),jwt).refresh(request,response);
  verify(refreshTokens,times(1)).save(any(RefreshToken.class)); verify(response).addHeader(eq("Set-Cookie"),contains("refresh_token")); assertThat(old.getRevokedAt()).isNotNull();
 }
}
