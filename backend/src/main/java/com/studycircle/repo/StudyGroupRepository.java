package com.studycircle.repo;
import com.studycircle.model.StudyGroup; import org.springframework.data.jpa.repository.JpaRepository; import java.util.List; import java.util.Optional;
public interface StudyGroupRepository extends JpaRepository<StudyGroup,Long>{
 List<StudyGroup> findByNameContainingIgnoreCaseOrSubjectContainingIgnoreCase(String n,String s);
 Optional<StudyGroup> findByInvitationToken(String token);
}
