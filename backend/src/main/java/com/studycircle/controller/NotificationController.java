package com.studycircle.controller;
import com.studycircle.model.AppNotification;
import com.studycircle.repo.NotificationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
@RestController @RequestMapping("/api/notifications")
public class NotificationController {
 private final NotificationRepository repo;
 public NotificationController(NotificationRepository r){repo=r;}

 @GetMapping
 public List<?> all(Authentication a){return repo.findByRecipientEmailOrderByCreatedAtDesc(a.getName());}

 @PostMapping("/{id}/read")
 public Map<String,String> read(@PathVariable Long id,Authentication a){
  AppNotification notification=repo.findById(id)
          .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Notification not found"));
  if(!notification.recipientEmail.equals(a.getName()))throw new AccessDeniedException("Not your notification");
  notification.read=true;repo.save(notification);return Map.of("message","Marked as read");
 }

 @PostMapping("/read-all")
 @Transactional
 public Map<String,Object> readAll(Authentication a){
  List<AppNotification> items=repo.findByRecipientEmailOrderByCreatedAtDesc(a.getName());
  items.forEach(n->{if(!n.read){n.read=true;}});
  repo.saveAll(items);return Map.of("message","All notifications marked as read","unreadCount",0);
 }

 @GetMapping("/unread-count")
 public Map<String,Object> unreadCount(Authentication a){return Map.of("unreadCount",repo.countByRecipientEmailAndReadFalse(a.getName()));}
}
