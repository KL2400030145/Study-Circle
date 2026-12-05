package com.studycircle.service;
import com.studycircle.model.AppUser; import com.studycircle.repo.UserRepository; import com.studycircle.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder; import org.springframework.stereotype.Service;
import java.util.Locale;
@Service
public class AuthService {
 private final UserRepository users; private final PasswordEncoder encoder; private final JwtService jwt;
 public AuthService(UserRepository u,PasswordEncoder e,JwtService j){users=u;encoder=e;jwt=j;}
 public record AuthResult(String token, Long id, String name, String email){}
 public AuthResult register(String name,String email,String password){
  String normalizedEmail=email.trim().toLowerCase(Locale.ROOT);
  if(users.existsByEmail(normalizedEmail)) throw new IllegalArgumentException("An account with this email already exists");
  AppUser u=new AppUser();u.name=name.trim();u.email=normalizedEmail;u.password=encoder.encode(password);users.save(u);return result(u);
 }
 public AuthResult login(String email,String password){
  AppUser u=users.findByEmail(email.trim().toLowerCase(Locale.ROOT)).orElseThrow(()->new IllegalArgumentException("Invalid email or password"));
  if(!encoder.matches(password,u.password)) throw new IllegalArgumentException("Invalid email or password"); return result(u);
 }
 private AuthResult result(AppUser u){return new AuthResult(jwt.generate(u.email),u.id,u.name,u.email);}
}
