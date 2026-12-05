package com.kitchentable.user;

import java.time.Instant;

public record AdminUserSummary(
        Long id,
        String name,
        String email,
        Role role,
        boolean enabled,
        Instant createdAt,
        long recipeCount
) {
}
