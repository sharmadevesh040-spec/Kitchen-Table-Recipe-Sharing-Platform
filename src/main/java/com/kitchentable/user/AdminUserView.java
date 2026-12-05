package com.kitchentable.user;

public record AdminUserView(
        Long id,
        String name,
        String email,
        Role role,
        String roleLabel,
        boolean enabled,
        String statusLabel,
        String joinedDate,
        long recipeCount,
        boolean isSelf
) {
}
