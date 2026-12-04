package com.dungeoneer.auth.application.port.out;

import com.dungeoneer.auth.application.dto.UserSummaryDto;
import com.dungeoneer.auth.domain.model.User;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepositoryPort {
    User save(User user);
    Optional<User> findById(UUID id);
    List<User> findAllByIds(List<UUID> ids);
    default List<UserSummaryDto> findSummariesByIds(List<UUID> ids) {
        return findAllByIds(ids).stream().map(UserSummaryDto::fromDomain).toList();
    }
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
    boolean existsByNickname(String nickname);
}

