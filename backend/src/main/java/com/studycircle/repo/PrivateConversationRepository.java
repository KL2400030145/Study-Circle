package com.studycircle.repo;
import com.studycircle.model.PrivateConversation;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface PrivateConversationRepository extends JpaRepository<PrivateConversation,Long> {
 Optional<PrivateConversation> findByParticipantOneAndParticipantTwo(String participantOne,String participantTwo);
 List<PrivateConversation> findByParticipantOneOrParticipantTwoOrderByCreatedAtDesc(String participantOne,String participantTwo);
}
