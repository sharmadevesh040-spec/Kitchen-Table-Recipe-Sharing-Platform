package com.kitchentable.recipe;

import com.kitchentable.recipe.RecipeViewModels.PhotoView;

import java.util.List;

public final class RecipeDiscoveryViewModels {

    private RecipeDiscoveryViewModels() {
    }

    public record RecipeSearchFilter(
            String q,
            RecipeCategory category,
            RecipeDifficulty difficulty,
            Integer maxMinutes,
            String sort
    ) {
        public boolean hasActiveFilters() {
            return (q != null && !q.isBlank())
                    || category != null
                    || difficulty != null
                    || maxMinutes != null
                    || (sort != null && !sort.equals("newest"));
        }
    }

    public record RecipeCardView(
            Long id,
            String title,
            String summary,
            String authorName,
            String categoryLabel,
            String difficultyLabel,
            int totalMinutes,
            String averageRatingText,
            int ratingCount,
            int commentCount,
            String coverUrl
    ) {
    }

    public record CommentView(
            Long id,
            String authorName,
            String body,
            String formattedTime,
            boolean canDelete
    ) {
    }

    public record RecipeDetailView(
            Long id,
            String title,
            String summary,
            String categoryLabel,
            String difficultyLabel,
            int prepMinutes,
            int cookMinutes,
            int totalMinutes,
            int servings,
            String authorName,
            RecipeStatus status,
            String statusLabel,
            String statusCssClass,
            String rejectionReason,
            boolean showStatusBanner,
            boolean showAdminReviewLink,
            String reviewQueueUrl,
            boolean canDeleteRecipe,
            boolean isRegularUser,
            boolean isOwner,
            boolean isApproved,
            boolean ratingsEnabled,
            boolean commentsEnabled,
            boolean canRate,
            boolean showOwnRecipeNote,
            boolean canComment,
            Integer currentUserStars,
            String averageRatingLabel,
            int ratingCount,
            int commentCount,
            List<String> ingredients,
            List<String> instructions,
            List<PhotoView> photos,
            List<CommentView> comments
    ) {
    }
}
