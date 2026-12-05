package com.studycircle.model;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
public class PrivateMessage {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(nullable=false) public Long conversationId;
 @Column(nullable=false) public String senderEmail;
 @Column(nullable=false,length=4000) public String content;
 public Instant sentAt=Instant.now();
 public boolean read=false;
 public PrivateMessage(){}
}
