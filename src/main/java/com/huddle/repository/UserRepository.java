package com.huddle.repository;

import com.huddle.entity.User;
import com.huddle.enums.UserType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    @Query("""
            select u.id from User u
            where u.userType = :type
              and not exists (
                  select s.id from AuthSession s
                  where s.user = u and s.expiresAt > :cutoff)
            """)
    List<UUID> findIdsWithoutSessionAfter(@Param("type") UserType type, @Param("cutoff") Instant cutoff);

    /** Sessions of deleted users are removed by the database cascade. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from User u where u.id in :ids")
    int deleteByIds(@Param("ids") Collection<UUID> ids);
}