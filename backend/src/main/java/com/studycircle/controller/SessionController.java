package com.studycircle.controller;
import com.studycircle.model.StudySession;import com.studycircle.repo.StudySessionRepository;import org.springframework.web.bind.annotation.*;import org.springframework.security.core.Authentication;import java.time.Instant;import java.util.*;
@RestController @RequestMapping("/api/sessions")
public class SessionController {
 private final StudySessionRepository repo;public SessionController(StudySessionRepository r){repo=r;}
 @GetMapping public List<StudySession> all(){return repo.findAllByOrderByStartsAtAsc();}
 @PostMapping public StudySession create(@RequestBody Map<String,String> b,Authentication a){StudySession s=new StudySession();s.title=b.get("title");s.subject=b.get("subject");s.description=b.getOrDefault("description","");s.startsAt=Instant.parse(b.get("startsAt"));s.hostEmail=a.getName();return repo.save(s);}
}
