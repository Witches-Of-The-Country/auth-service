package com.dungeoneer.auth.application.port.in;

import com.dungeoneer.auth.application.dto.UserProfileDto;
import com.dungeoneer.auth.application.dto.UserSummaryDto;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GetProfileUseCase {
    Optional<UserProfileDto> getProfileFromToken(String token);

    Optional<UserProfileDto> getProfileByUserId(UUID userId);

    List<UserSummaryDto> getUserSummaries(List<UUID> ids);
}
