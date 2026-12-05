package com.studycircle.model;
import jakarta.persistence.*;import java.time.Instant;
@Entity public class StudySession {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 public String title;public String subject;@Column(length=1200)public String description;public String hostEmail;public Instant startsAt;public Instant createdAt=Instant.now();
 public StudySession(){}
}
