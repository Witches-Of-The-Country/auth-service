package com.dungeoneer.auth.application.dto;

import com.dungeoneer.auth.domain.model.User;

import java.util.UUID;

public record UserSummaryDto(
        UUID id,
        String nickname,
        String avatarUrl
) {
    public static UserSummaryDto fromDomain(User user) {
        return new UserSummaryDto(
                user.getId(),
                user.getNickname(),
                user.getAvatarUrl()
        );
    }
}
