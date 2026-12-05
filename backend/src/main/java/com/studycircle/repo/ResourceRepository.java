package com.studycircle.repo;
import com.studycircle.model.StudyResource;import org.springframework.data.jpa.repository.JpaRepository;import java.util.List;
public interface ResourceRepository extends JpaRepository<StudyResource,Long>{List<StudyResource> findByTitleContainingIgnoreCaseOrSubjectContainingIgnoreCase(String t,String s);}
