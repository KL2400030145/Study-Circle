package com.studycircle.repo;
import com.studycircle.model.AppNotification;import org.springframework.data.jpa.repository.JpaRepository;import java.util.List;
public interface NotificationRepository extends JpaRepository<AppNotification,Long>{List<AppNotification> findByRecipientEmailOrderByCreatedAtDesc(String email);long countByRecipientEmailAndReadFalse(String email);}
