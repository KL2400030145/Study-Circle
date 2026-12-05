package com.studycircle.controller;
import org.springframework.security.access.AccessDeniedException;
import com.studycircle.model.ChatMessage;import com.studycircle.repo.*;import org.springframework.messaging.simp.SimpMessagingTemplate;import org.springframework.web.bind.annotation.*;import org.springframework.security.core.Authentication;
import java.util.*;
@RestController @RequestMapping("/api/groups/{groupId}/messages")
public class ChatController {
 private final ChatMessageRepository messages;private final GroupMemberRepository members;private final SimpMessagingTemplate broker;
  private final UserRepository users;private final StudyGroupRepository groups;
  public ChatController(ChatMessageRepository m,GroupMemberRepository gm,SimpMessagingTemplate b,UserRepository u,StudyGroupRepository g){messages=m;members=gm;broker=b;users=u;groups=g;}
  @GetMapping public List<Map<String,Object>> history(@PathVariable Long groupId,Authentication a){check(groupId,a.getName());return messages.findTop100ByGroupIdOrderBySentAtAsc(groupId).stream().map(this::view).toList();}
  @PostMapping public Map<String,Object> send(@PathVariable Long groupId,@RequestBody Map<String,String> body,Authentication a){
  check(groupId,a.getName());String content=body.getOrDefault("content","").trim();if(content.isBlank()||content.length()>4000)throw new IllegalArgumentException("Message must contain 1–4000 characters");
  ChatMessage m=new ChatMessage();m.groupId=groupId;m.senderEmail=a.getName();m.content=content;m=messages.save(m);Map<String,Object> result=view(m);broker.convertAndSend("/topic/groups/"+groupId,result);return result;
 }
  private void check(Long id,String email){if(!groups.existsById(id))throw new IllegalArgumentException("Group not found");if(!members.existsByGroupIdAndEmail(id,email))throw new AccessDeniedException("Group membership required");}
  private Map<String,Object> view(ChatMessage m){Map<String,Object> v=new LinkedHashMap<>();v.put("id",m.id);v.put("groupId",m.groupId);v.put("senderEmail",m.senderEmail);v.put("content",m.content);v.put("sentAt",m.sentAt);users.findByEmail(m.senderEmail).ifPresent(u->v.put("senderName",u.name));return v;}
}
