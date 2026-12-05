package com.kitchentable.recipe;

import java.time.Instant;
import java.util.List;

public final class RecipeViewModels {

    private RecipeViewModels() {
    }

    public record PhotoView(
            Long id,
            String url,
            String altText,
            String originalName
    ) {
    }

    public record MyRecipeRow(
            Long id,
            String title,
            String categoryLabel,
            RecipeStatus status,
            String statusLabel,
            String statusCssClass,
            String rejectionReason,
            String coverUrl,
            int ratingCount,
            int commentCount,
            String createdDate
    ) {
    }

    public record RejectedRecipeAttention(
            Long id,
            String title,
            String rejectionReason,
            String updatedDate
    ) {
    }

    public record RecentFeedbackItem(
            String kindLabel,
            String actorName,
            Long recipeId,
            String recipeTitle,
            String summaryText,
            String formattedTime,
            Instant timestamp
    ) {
    }

    public record UserDashboardView(
            long totalRecipes,
            long approvedCount,
            long pendingCount,
            long rejectedCount,
            long ratingsReceived,
            long commentsReceived,
            String averageRatingDisplay,
            List<RejectedRecipeAttention> rejectedRecipes,
            List<RecentFeedbackItem> recentFeedback
    ) {
    }
}
