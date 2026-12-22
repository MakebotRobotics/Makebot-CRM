package com.makebot.crm.user;
import org.springframework.beans.factory.annotation.Value; import org.springframework.boot.CommandLineRunner; import org.springframework.context.annotation.*; import org.springframework.security.crypto.password.PasswordEncoder;
@Configuration public class FirstAdminInitializer {
 @Bean CommandLineRunner createFirstAdmin(UserRepository users,PasswordEncoder encoder,@Value("${APP_ADMIN_EMAIL:}") String email,@Value("${APP_ADMIN_PASSWORD:}") String password,@Value("${APP_ADMIN_NAME:Administrator}") String name){return args->{if(users.count()==0&&!email.isBlank()&&!password.isBlank())users.save(new User(email.toLowerCase(),encoder.encode(password),name,Role.ADMIN));};}
}
