package com.studycircle.model;
import jakarta.persistence.*;import java.time.Instant;
@Entity public class StudyResource {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 public String title;public String subject;public String fileName;public String storedName;public String ownerEmail;public Long groupId;
 public Instant uploadedAt=Instant.now();public StudyResource(){}
}
