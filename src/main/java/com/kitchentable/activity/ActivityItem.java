package com.kitchentable.activity;

import java.time.Instant;

public record ActivityItem(
        Long id,
        String type,
        String typeLabel,
        String actorName,
        Long recipeId,
        String recipeTitle,
        String details,
        String formattedTime,
        Instant createdAt
) {
}
