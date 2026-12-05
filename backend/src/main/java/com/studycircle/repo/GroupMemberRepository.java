package com.studycircle.repo;
import com.studycircle.model.GroupMember; import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface GroupMemberRepository extends JpaRepository<GroupMember,Long>{
 boolean existsByGroupIdAndEmail(Long id,String email);
 List<GroupMember> findByGroupId(Long id);
 List<GroupMember> findByEmail(String email);
 Optional<GroupMember> findByGroupIdAndEmail(Long id,String email);
 void deleteByGroupIdAndEmail(Long id,String email);
 long countByGroupId(Long id);
}
