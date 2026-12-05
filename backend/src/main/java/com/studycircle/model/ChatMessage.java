package com.studycircle.model;
import jakarta.persistence.*;import java.time.Instant;
@Entity public class ChatMessage {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 public Long groupId;public String senderEmail;@Column(length=4000) public String content;public Instant sentAt=Instant.now();
 public ChatMessage(){}
}
