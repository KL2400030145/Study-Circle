package com.studycircle.controller;
import com.studycircle.service.AuthService; import com.studycircle.repo.UserRepository;
import jakarta.validation.constraints.*; import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*; import org.springframework.security.core.Authentication;
import java.util.Map;
@RestController @RequestMapping("/api/auth") @Validated
public class AuthController {
 private final AuthService auth; private final UserRepository users;
 public AuthController(AuthService a,UserRepository u){auth=a;users=u;}
 public record RegisterRequest(@NotBlank String name,@Email @NotBlank String email,@Size(min=8) String password){}
 public record LoginRequest(@Email @NotBlank String email,@NotBlank String password){}
 @PostMapping("/register") public AuthService.AuthResult register(@RequestBody RegisterRequest r){return auth.register(r.name(),r.email(),r.password());}
 @PostMapping("/login") public AuthService.AuthResult login(@RequestBody LoginRequest r){return auth.login(r.email(),r.password());}
 @GetMapping("/me") public Object me(Authentication a){var u=users.findByEmail(a.getName()).orElseThrow();return profile(u);}
 @PutMapping("/profile") public Object update(@RequestBody Map<String,Object> body,Authentication a){
  var u=users.findByEmail(a.getName()).orElseThrow();
  u.name=String.valueOf(body.getOrDefault("name",u.name)).trim();
  u.bio=String.valueOf(body.getOrDefault("bio",u.bio==null?"":u.bio));
  u.interests=String.valueOf(body.getOrDefault("interests",u.interests==null?"":u.interests));
  u.course=String.valueOf(body.getOrDefault("course",u.course==null?"":u.course));
  u.branch=String.valueOf(body.getOrDefault("branch",u.branch==null?"":u.branch));
  if(body.containsKey("year")&&body.get("year")!=null)u.year=Integer.parseInt(String.valueOf(body.get("year")));
  if(body.containsKey("profileVisible"))u.profileVisible=Boolean.parseBoolean(String.valueOf(body.get("profileVisible")));
  users.save(u);return profile(u);
 }
 private Map<String,Object> profile(com.studycircle.model.AppUser u){return Map.ofEntries(Map.entry("id",u.id),Map.entry("name",u.name),Map.entry("email",u.email),Map.entry("bio",u.bio==null?"":u.bio),Map.entry("interests",u.interests==null?"":u.interests),Map.entry("course",u.course==null?"":u.course),Map.entry("branch",u.branch==null?"":u.branch),Map.entry("year",u.year==null?"":u.year),Map.entry("profileVisible",Boolean.TRUE.equals(u.profileVisible)));}
}
