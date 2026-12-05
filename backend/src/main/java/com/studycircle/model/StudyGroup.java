package com.studycircle.model;
import jakarta.persistence.*; import java.time.Instant;
@Entity public class StudyGroup {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(nullable=false) public String name; @Column(length=1500) public String description;
 public String subject; public boolean isPrivate=false; public String ownerEmail;
 @Column(unique=true) public String invitationToken;
 public Instant invitationExpiresAt;
 public Boolean invitationRevoked=false;
 public Instant createdAt=Instant.now();
 public StudyGroup(){}
}
