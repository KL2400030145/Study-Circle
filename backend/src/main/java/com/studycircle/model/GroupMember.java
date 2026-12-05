package com.studycircle.model;
import jakarta.persistence.*; import java.time.Instant;
@Entity @Table(uniqueConstraints=@UniqueConstraint(columnNames={"groupId","email"}))
public class GroupMember {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 public Long groupId; public String email; public String role="MEMBER"; public Instant joinedAt=Instant.now();
 public GroupMember(){}
}
