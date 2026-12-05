package com.kitchentable.stats;

import java.util.List;

public final class AdminStatsModels {

    private AdminStatsModels() {
    }

    public record PendingQueueItem(
            Long id,
            String title,
            String authorName,
            String categoryLabel,
            String submittedDate,
            String reviewUrl
    ) {
    }

    public record AdminOverviewView(
            long userCount,
            long approvedRecipes,
            long pendingRecipes,
            long commentsLast7Days,
            List<PendingQueueItem> oldestPending
    ) {
    }

    public record DailyCount(String date, long count) {
    }

    public record LabeledCount(String label, long count) {
    }

    public record StatisticsChartData(
            List<DailyCount> submissionsPerDay,
            List<DailyCount> commentsPerDay,
            List<LabeledCount> ratingDistribution,
            List<LabeledCount> recipesByStatus
    ) {
    }

    public record TopRecipeRow(
            Long id,
            String title,
            String authorName,
            String averageRatingText,
            int ratingCount
    ) {
    }

    public record MostCommentedRow(
            Long id,
            String title,
            String authorName,
            int commentCount
    ) {
    }

    public record CategoryApprovalRow(
            String categoryLabel,
            long total,
            long approved,
            long pending,
            long rejected,
            String approvalRate
    ) {
    }

    public record StatisticsTablesView(
            List<TopRecipeRow> topRated,
            List<MostCommentedRow> mostCommented,
            List<CategoryApprovalRow> categoryBreakdown
    ) {
    }
}
