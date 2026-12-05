package com.studycircle.repo;
import com.studycircle.model.ConnectionRequest;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface ConnectionRequestRepository extends JpaRepository<ConnectionRequest,Long> {
 interface Participants {
  String getSenderEmail();
  String getReceiverEmail();
 }

 Optional<ConnectionRequest> findBySenderEmailAndReceiverEmail(String sender,String receiver);
 Optional<ConnectionRequest> findBySenderEmailAndReceiverEmailAndStatus(String sender,String receiver,String status);
 List<ConnectionRequest> findByReceiverEmailAndStatusOrderByCreatedAtDesc(String receiver,String status);
 List<ConnectionRequest> findBySenderEmailAndStatusOrderByCreatedAtDesc(String sender,String status);
 List<ConnectionRequest> findBySenderEmailOrReceiverEmailOrderByCreatedAtDesc(String sender,String receiver);

 @Query("select r.senderEmail as senderEmail, r.receiverEmail as receiverEmail from ConnectionRequest r where r.id = :id")
 Optional<Participants> findParticipantsById(@Param("id") Long id);

 @Lock(LockModeType.PESSIMISTIC_WRITE)
 @Query("select r from ConnectionRequest r where r.id = :id")
 Optional<ConnectionRequest> findByIdForUpdate(@Param("id") Long id);
}
