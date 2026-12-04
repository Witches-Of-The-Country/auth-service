package com.dungeoneer.auth.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<UserJpaEntity, UUID> {
    interface UserSummaryProjection {
        UUID getId();
        String getNickname();
        String getAvatarUrl();
    }

    Optional<UserJpaEntity> findByEmail(String email);
    Optional<UserJpaEntity> findByNickname(String nickname);
    boolean existsByEmail(String email);
    boolean existsByNickname(String nickname);

    @Query("SELECT u.id AS id, u.nickname AS nickname, u.avatarUrl AS avatarUrl FROM UserJpaEntity u WHERE u.id IN :ids")
    List<UserSummaryProjection> findSummariesByIdIn(@Param("ids") List<UUID> ids);
}
