package com.studycircle.controller;

import com.studycircle.model.*;
import com.studycircle.repo.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/groups")
public class GroupController {
 private final StudyGroupRepository groups;
 private final GroupMemberRepository members;
 private final UserRepository users;
 private final NotificationRepository notifications;

 public GroupController(StudyGroupRepository g,GroupMemberRepository m,UserRepository u,NotificationRepository n){
  groups=g; members=m; users=u; notifications=n;
 }

 public record GroupRequest(String name,String description,String subject,boolean isPrivate){}
 public record GroupUpdate(String name,String description,String subject,Boolean isPrivate){}
 public record InviteResponse(String token,String url,Instant expiresAt,boolean revoked){}

 @GetMapping
 public List<Map<String,Object>> all(@RequestParam(required=false)String q,Authentication a){
  List<StudyGroup> list=(q==null||q.isBlank())?groups.findAll():groups.findByNameContainingIgnoreCaseOrSubjectContainingIgnoreCase(q,q);
  return list.stream().filter(g->!g.isPrivate||isOwner(g,a.getName())||members.existsByGroupIdAndEmail(g.id,a.getName()))
   .map(g->groupView(g,a.getName())).toList();
 }

 @PostMapping
 public Map<String,Object> create(@RequestBody GroupRequest r,Authentication a){
  if(r.name()==null||r.name().isBlank())throw new IllegalArgumentException("Group name is required");
  StudyGroup g=new StudyGroup();
  g.name=r.name().trim();g.description=r.description()==null?"":r.description().trim();
  g.subject=r.subject()==null||r.subject().isBlank()?"General":r.subject().trim();
  g.isPrivate=r.isPrivate();g.ownerEmail=a.getName();g.invitationToken=secureToken();groups.save(g);
  GroupMember m=new GroupMember();m.groupId=g.id;m.email=a.getName();m.role="OWNER";members.save(m);
  return groupView(g,a.getName());
 }

 @GetMapping("/{id}")
 public Map<String,Object> details(@PathVariable Long id,Authentication a){
  StudyGroup g=groups.findById(id).orElseThrow(()->new IllegalArgumentException("Group not found"));
  if(g.isPrivate&&!isOwner(g,a.getName())&&!members.existsByGroupIdAndEmail(id,a.getName()))
   throw new AccessDeniedException("This group is private");
  return groupView(g,a.getName());
 }

 @PutMapping("/{id}")
 public Map<String,Object> update(@PathVariable Long id,@RequestBody GroupUpdate r,Authentication a){
  StudyGroup g=requireOwnerOrAdmin(id,a.getName());
  if(r.name()!=null){if(r.name().isBlank())throw new IllegalArgumentException("Group name is required");g.name=r.name().trim();}
  if(r.description()!=null)g.description=r.description();
  if(r.subject()!=null)g.subject=r.subject();
  if(r.isPrivate()!=null)g.isPrivate=r.isPrivate();
  return groupView(groups.save(g),a.getName());
 }

 @DeleteMapping("/{id}")
 public Map<String,String> delete(@PathVariable Long id,Authentication a){
  StudyGroup g=groups.findById(id).orElseThrow(()->new IllegalArgumentException("Group not found"));
  if(!isOwner(g,a.getName()))throw new AccessDeniedException("Only the owner can delete this group");
  members.findByGroupId(id).forEach(m->members.delete(m));
  groups.delete(g);return Map.of("message","Group deleted");
 }

 @PostMapping("/{id}/join")
 public Map<String,Object> join(@PathVariable Long id,Authentication a){
  StudyGroup g=groups.findById(id).orElseThrow(()->new IllegalArgumentException("Group not found"));
  if(g.isPrivate)throw new IllegalArgumentException("Use a valid invitation link to join this private group");
  return addMember(g,a.getName(),"MEMBER");
 }

 @PostMapping("/invite/{token}/join")
 public Map<String,Object> joinByToken(@PathVariable String token,Authentication a){
  StudyGroup g=validInvite(token);
  return addMember(g,a.getName(),"MEMBER");
 }

 @GetMapping("/invite/{token}")
 public Map<String,Object> inviteInfo(@PathVariable String token){
  StudyGroup g=validInvite(token);
  Map<String,Object> result=new LinkedHashMap<>();
  result.put("id",g.id);result.put("name",g.name);result.put("description",g.description);
  result.put("subject",g.subject);result.put("isPrivate",g.isPrivate);result.put("ownerEmail",ownerEmail(g));
  result.put("memberCount",members.countByGroupId(g.id));
  String owner=ownerEmail(g);
  if(owner!=null)users.findByEmail(owner).ifPresent(u->{result.put("creatorName",u.name);});
  return result;
 }

 @PostMapping("/{id}/invite/regenerate")
 public InviteResponse regenerateInvite(@PathVariable Long id,@RequestParam(required=false) Instant expiresAt,Authentication a){
  if(expiresAt!=null&&!expiresAt.isAfter(Instant.now()))throw new IllegalArgumentException("Invitation expiry must be in the future");
  StudyGroup g=requireOwner(id,a.getName());g.invitationToken=secureToken();g.invitationRevoked=false;g.invitationExpiresAt=expiresAt;g=groups.save(g);
  return new InviteResponse(g.invitationToken,null,g.invitationExpiresAt,false);
 }

 @PostMapping("/{id}/invite/revoke")
 public InviteResponse revokeInvite(@PathVariable Long id,Authentication a){
  StudyGroup g=requireOwner(id,a.getName());g.invitationRevoked=true;g=groups.save(g);
  return new InviteResponse(g.invitationToken,null,g.invitationExpiresAt,true);
 }

 @PostMapping("/{id}/leave")
 public Map<String,String> leave(@PathVariable Long id,Authentication a){
  StudyGroup g=groups.findById(id).orElseThrow(()->new IllegalArgumentException("Group not found"));
  if(isOwner(g,a.getName()))throw new AccessDeniedException("The owner cannot leave; delete the group or transfer ownership");
  members.deleteByGroupIdAndEmail(id,a.getName());return Map.of("message","Left group");
 }

 @DeleteMapping("/{id}/members/{email}")
 public Map<String,String> removeMember(@PathVariable Long id,@PathVariable String email,Authentication a){
  StudyGroup g=requireOwnerOrAdmin(id,a.getName());
  if(isOwner(g,email))throw new IllegalArgumentException("The owner cannot be removed");
  members.deleteByGroupIdAndEmail(id,email);return Map.of("message","Member removed");
 }

 @PostMapping("/{id}/members/{email}/role")
 public Map<String,String> assignRole(@PathVariable Long id,@PathVariable String email,@RequestParam String role,Authentication a){
  StudyGroup g=requireOwner(id,a.getName());if(!Set.of("MEMBER","ADMIN").contains(role))throw new IllegalArgumentException("Invalid role");
  GroupMember m=members.findByGroupIdAndEmail(id,email).orElseThrow(()->new IllegalArgumentException("Member not found"));
  m.role=role;members.save(m);return Map.of("message","Role updated");
 }

 @GetMapping("/{id}/members")
 public List<Map<String,Object>> memberList(@PathVariable Long id,Authentication a){
  requireMember(id,a.getName());
  return members.findByGroupId(id).stream().map(m->{
   Map<String,Object> v=new LinkedHashMap<>();v.put("email",m.email);v.put("role",m.role);v.put("joinedAt",m.joinedAt);
   users.findByEmail(m.email).ifPresent(u->{v.put("name",u.name);v.put("course",u.course);v.put("branch",u.branch);});
   return v;
  }).toList();
 }

 private Map<String,Object> addMember(StudyGroup g,String email,String role){
  if(!members.existsByGroupIdAndEmail(g.id,email)){
   GroupMember m=new GroupMember();m.groupId=g.id;m.email=email;m.role=role;members.save(m);
   String owner=ownerEmail(g);
   if(owner!=null&&!owner.equals(email)){
    AppNotification notification=new AppNotification();notification.recipientEmail=owner;
    notification.message=email+" joined "+g.name;notification.type="GROUP_MEMBERSHIP";
    notification.link="/groups/"+g.id;notifications.save(notification);
   }
  }
  return groupView(g,email);
 }

 private Map<String,Object> groupView(StudyGroup g,String email){
  Map<String,Object> v=new LinkedHashMap<>();
  v.put("id",g.id);v.put("name",g.name);v.put("description",g.description);v.put("subject",g.subject);
  v.put("ownerEmail",ownerEmail(g));v.put("isPrivate",g.isPrivate);v.put("createdAt",g.createdAt);
  v.put("memberCount",members.countByGroupId(g.id));v.put("isMember",members.existsByGroupIdAndEmail(g.id,email));
  members.findByGroupIdAndEmail(g.id,email).ifPresent(m->v.put("role",m.role));
  if(isOwner(g,email)){v.put("invitationToken",g.invitationToken);v.put("invitationRevoked",Boolean.TRUE.equals(g.invitationRevoked));}
  return v;
 }

 private StudyGroup validInvite(String token){
  if(token==null||token.isBlank())throw new IllegalArgumentException("Invalid invitation link");
  StudyGroup g=groups.findByInvitationToken(token).orElseThrow(()->new IllegalArgumentException("Invalid invitation link"));
  if(Boolean.TRUE.equals(g.invitationRevoked))throw new IllegalArgumentException("This invitation link has been revoked");
  if(g.invitationExpiresAt!=null&&g.invitationExpiresAt.isBefore(Instant.now()))throw new IllegalArgumentException("This invitation link has expired");
  return g;
 }
 private void requireMember(Long id,String email){if(!members.existsByGroupIdAndEmail(id,email))throw new AccessDeniedException("Join this group first");}
 private StudyGroup requireOwner(Long id,String email){StudyGroup g=groups.findById(id).orElseThrow(()->new IllegalArgumentException("Group not found"));if(!isOwner(g,email))throw new AccessDeniedException("Only the owner can perform this action");return g;}
 private StudyGroup requireOwnerOrAdmin(Long id,String email){StudyGroup g=groups.findById(id).orElseThrow(()->new IllegalArgumentException("Group not found"));if(!isOwner(g,email)){GroupMember m=members.findByGroupIdAndEmail(id,email).orElseThrow(()->new AccessDeniedException("Permission denied"));if(!"ADMIN".equals(m.role))throw new AccessDeniedException("Permission denied");}return g;}
 private boolean isOwner(StudyGroup g,String email){return email!=null&&(email.equals(g.ownerEmail)||members.findByGroupIdAndEmail(g.id,email).map(m->"OWNER".equals(m.role)).orElse(false));}
 private String ownerEmail(StudyGroup g){if(g.ownerEmail!=null&&!g.ownerEmail.isBlank())return g.ownerEmail;return members.findByGroupId(g.id).stream().filter(m->"OWNER".equals(m.role)).map(m->m.email).filter(Objects::nonNull).findFirst().orElse(null);}
 private String secureToken(){byte[] bytes=new byte[32];new SecureRandom().nextBytes(bytes);StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format("%02x",b));return s.toString();}
}
