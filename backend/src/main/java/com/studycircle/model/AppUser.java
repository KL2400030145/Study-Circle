package com.studycircle.model;
import jakarta.persistence.*; import java.time.Instant;
@Entity @Table(name="app_users")
public class AppUser {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(nullable=false,unique=true) public String email;
 @Column(nullable=false) public String password;
 @Column(nullable=false) public String name;
 public String bio; public String interests;
 public String course; public String branch;
 @Column(name="study_year") public Integer year;
 public Boolean profileVisible=true;
 public Instant createdAt=Instant.now();
 public AppUser(){}
}
