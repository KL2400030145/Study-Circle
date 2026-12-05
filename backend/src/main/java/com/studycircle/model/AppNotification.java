package com.studycircle.model;
import jakarta.persistence.*;import java.time.Instant;
@Entity public class AppNotification {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY)public Long id;
 public String recipientEmail;@Column(length=1000)public String message;public boolean read=false;public Instant createdAt=Instant.now();public AppNotification(){}
 public String type; public String link;
}
