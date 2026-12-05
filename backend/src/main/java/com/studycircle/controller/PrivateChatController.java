package com.studycircle.controller;
import org.springframework.security.access.AccessDeniedException;

import com.studycircle.model.*;
import com.studycircle.repo.*;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@RestController
@RequestMapping("/api/private")
public class PrivateChatController {
 private final ConnectionRequestRepository connections;
 private final PrivateConversationRepository conversations;
 private final PrivateMessageRepository messages;
 private final UserRepository users;
 private final NotificationRepository notifications;
 private final SimpMessagingTemplate broker;

 public PrivateChatController(ConnectionRequestRepository c,PrivateConversationRepository cv,PrivateMessageRepository m,UserRepository u,NotificationRepository n,SimpMessagingTemplate b){connections=c;conversations=cv;messages=m;users=u;notifications=n;broker=b;}

 @PostMapping("/conversations/{email}")
 @Transactional
 public Map<String,Object> conversation(@PathVariable String email,Authentication a){
  String me=a.getName();String peer=email.trim().toLowerCase(Locale.ROOT);
  lockPair(me,peer);
  if(!connected(me,peer))throw new IllegalArgumentException("Private chat requires an accepted connection");
  String one=me.compareTo(peer)<0?me:peer;String two=me.compareTo(peer)<0?peer:me;
  PrivateConversation c=conversations.findByParticipantOneAndParticipantTwo(one,two).orElseGet(()->{PrivateConversation n=new PrivateConversation();n.participantOne=one;n.participantTwo=two;return conversations.save(n);});
  return conversationView(c,me);
 }

 @GetMapping("/conversations")
 public List<Map<String,Object>> conversationList(Authentication a){return conversations.findByParticipantOneOrParticipantTwoOrderByCreatedAtDesc(a.getName(),a.getName()).stream().filter(c->c.participantOne!=null&&c.participantTwo!=null).filter(c->connected(c.participantOne,c.participantTwo)).map(c->conversationView(c,a.getName())).toList();}

 @GetMapping("/conversations/{id}/messages")
 @Transactional
 public List<Map<String,Object>> history(@PathVariable Long id,Authentication a){
  PrivateConversation c=requireParticipant(id,a.getName());
  List<PrivateMessage> history=messages.findTop100ByConversationIdOrderBySentAtAsc(id);
  boolean changed=false;
  for(PrivateMessage message:history)if(!Objects.equals(message.senderEmail,a.getName())&&!message.read){message.read=true;changed=true;}
  if(changed)messages.saveAll(history);
  return history.stream().map(this::messageView).toList();
 }

 @PostMapping("/conversations/{id}/messages")
 @Transactional
 public Map<String,Object> send(@PathVariable Long id,@RequestBody Map<String,String> body,Authentication a){
  PrivateConversation c=requireParticipant(id,a.getName());
  String content=body.getOrDefault("content","").trim();if(content.isBlank()||content.length()>4000)throw new IllegalArgumentException("Message must contain 1–4000 characters");
  PrivateMessage m=new PrivateMessage();m.conversationId=id;m.senderEmail=a.getName();m.content=content;m=messages.save(m);
  String peer=a.getName().equals(c.participantOne)?c.participantTwo:c.participantOne;
  Map<String,Object> result=messageView(m);broker.convertAndSend("/topic/private/"+id,result);
  AppNotification n=new AppNotification();n.recipientEmail=peer;n.message="New private message from "+a.getName();n.type="PRIVATE_MESSAGE";n.link="/messages";notifications.save(n);return result;
 }

 private boolean connected(String a,String b){return connections.findBySenderEmailAndReceiverEmailAndStatus(a,b,"ACCEPTED").isPresent()||connections.findBySenderEmailAndReceiverEmailAndStatus(b,a,"ACCEPTED").isPresent();}
 private PrivateConversation requireParticipant(Long id,String email){PrivateConversation c=conversations.findById(id).orElseThrow(()->new IllegalArgumentException("Conversation not found"));if(c.participantOne==null||c.participantTwo==null)throw new AccessDeniedException("Conversation participants are unavailable");if(!Objects.equals(c.participantOne,email)&&!Objects.equals(c.participantTwo,email))throw new AccessDeniedException("Access denied");lockPair(c.participantOne,c.participantTwo);if(!connected(c.participantOne,c.participantTwo))throw new AccessDeniedException("An accepted connection is required to use this conversation");return c;}
 private void lockPair(String first,String second){if(users.lockUsersByEmails(List.of(first,second)).size()!=2)throw new AccessDeniedException("Conversation participants are unavailable");}
 private Map<String,Object> conversationView(PrivateConversation c,String me){String peer=me.equals(c.participantOne)?c.participantTwo:c.participantOne;Map<String,Object> v=new LinkedHashMap<>();v.put("id",c.id);v.put("participantEmail",peer);v.put("unreadCount",messages.countByConversationIdAndSenderEmailNotAndReadFalse(c.id,me));if(peer!=null)users.findByEmail(peer).ifPresent(u->{v.put("participantName",u.name);v.put("participantCourse",u.course);});return v;}
 private Map<String,Object> messageView(PrivateMessage m){Map<String,Object> v=new LinkedHashMap<>();v.put("id",m.id);v.put("conversationId",m.conversationId);v.put("senderEmail",m.senderEmail);v.put("content",m.content);v.put("sentAt",m.sentAt);v.put("read",m.read);users.findByEmail(m.senderEmail).ifPresent(u->v.put("senderName",u.name));return v;}
}
