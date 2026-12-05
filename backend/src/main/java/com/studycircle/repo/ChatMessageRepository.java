package com.studycircle.repo;
import com.studycircle.model.ChatMessage;import org.springframework.data.jpa.repository.JpaRepository;import java.util.List;
public interface ChatMessageRepository extends JpaRepository<ChatMessage,Long>{List<ChatMessage> findTop100ByGroupIdOrderBySentAtAsc(Long id);}
