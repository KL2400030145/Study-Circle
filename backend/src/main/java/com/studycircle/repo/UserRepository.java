package com.studycircle.repo;

import com.studycircle.model.AppUser;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByEmail(String email);

    boolean existsByEmail(String email);

    @Query("""
            select u from AppUser u
            where u.profileVisible = true
              and lower(u.email) <> lower(:currentEmail)
              and (
                  :query = ''
                  or lower(coalesce(u.name, '')) like concat('%', :query, '%')
                  or lower(u.email) like concat('%', :query, '%')
              )
            order by lower(u.name), lower(u.email)
            """)
    List<AppUser> searchPublicProfiles(
            @Param("query") String query,
            @Param("currentEmail") String currentEmail);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where u.email in :emails order by u.email")
    List<AppUser> lockUsersByEmails(@Param("emails") Collection<String> emails);
}
