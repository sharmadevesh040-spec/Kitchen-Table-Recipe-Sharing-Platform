package com.kitchentable.recipe;

public record AdminRecipeRow(
        Long id,
        String title,
        String authorName,
        String categoryLabel,
        String submittedDate,
        RecipeStatus status,
        String statusLabel,
        String statusCssClass,
        boolean canApprove,
        boolean canReject
) {
}
