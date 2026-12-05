package com.studycircle.controller;

import com.studycircle.model.AppUser;
import com.studycircle.repo.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@RestController
@RequestMapping("/api/students")
public class StudentController {
 private final UserRepository users;
 public StudentController(UserRepository users){this.users=users;}

 @GetMapping
 public List<Map<String,Object>> search(@RequestParam(required=false) String q,Authentication a){
  String currentEmail=a.getName().trim().toLowerCase(Locale.ROOT);
  String needle=q==null?"":q.trim().toLowerCase(Locale.ROOT);
  return users.searchPublicProfiles(needle,currentEmail).stream().map(this::publicProfile).toList();
 }

 @GetMapping("/{email}")
 public Map<String,Object> profile(@PathVariable String email,Authentication a){
  String normalizedEmail=email.trim().toLowerCase(Locale.ROOT);
  String currentEmail=a.getName().trim().toLowerCase(Locale.ROOT);
  AppUser u=users.findByEmail(normalizedEmail)
          .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Student not found"));
  if(!Boolean.TRUE.equals(u.profileVisible)&&!u.email.equals(currentEmail))throw new AccessDeniedException("This profile is private");
  return publicProfile(u);
 }

 private Map<String,Object> publicProfile(AppUser u){
  Map<String,Object> v=new LinkedHashMap<>();
  v.put("id",u.id);v.put("name",u.name);v.put("email",u.email);v.put("bio",u.bio==null?"":u.bio);
  v.put("interests",u.interests==null?"":u.interests);v.put("course",u.course==null?"":u.course);
  v.put("branch",u.branch==null?"":u.branch);v.put("year",u.year==null?"":u.year);
  return v;
 }
}
