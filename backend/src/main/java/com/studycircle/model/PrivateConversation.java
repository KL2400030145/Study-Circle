package com.studycircle.model;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(uniqueConstraints=@UniqueConstraint(columnNames={"participantOne","participantTwo"}))
public class PrivateConversation {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(nullable=false) public String participantOne;
 @Column(nullable=false) public String participantTwo;
 public Instant createdAt=Instant.now();
 public PrivateConversation(){}
}
