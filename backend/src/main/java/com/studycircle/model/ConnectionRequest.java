package com.studycircle.model;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(uniqueConstraints=@UniqueConstraint(columnNames={"senderEmail","receiverEmail"}))
public class ConnectionRequest {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(nullable=false) public String senderEmail;
 @Column(nullable=false) public String receiverEmail;
 @Column(nullable=false) public String status="PENDING";
 public Instant createdAt=Instant.now();
 public Instant acceptedAt;
 public ConnectionRequest(){}
}
