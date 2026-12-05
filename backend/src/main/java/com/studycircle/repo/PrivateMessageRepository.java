package com.studycircle.repo;
import com.studycircle.model.PrivateMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PrivateMessageRepository extends JpaRepository<PrivateMessage,Long> {
 List<PrivateMessage> findTop100ByConversationIdOrderBySentAtAsc(Long conversationId);
 long countByConversationIdAndSenderEmailNotAndReadFalse(Long conversationId,String email);
}
