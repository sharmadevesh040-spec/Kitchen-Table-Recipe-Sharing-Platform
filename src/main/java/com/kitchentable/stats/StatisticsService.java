package com.kitchentable.stats;

import com.kitchentable.activity.TimeFormatting;
import com.kitchentable.feedback.CommentRepository;
import com.kitchentable.feedback.RatingRepository;
import com.kitchentable.recipe.Recipe;
import com.kitchentable.recipe.RecipeCategory;
import com.kitchentable.recipe.RecipeRepository;
import com.kitchentable.recipe.RecipeStatus;
import com.kitchentable.stats.AdminStatsModels.AdminOverviewView;
import com.kitchentable.stats.AdminStatsModels.CategoryApprovalRow;
import com.kitchentable.stats.AdminStatsModels.DailyCount;
import com.kitchentable.stats.AdminStatsModels.LabeledCount;
import com.kitchentable.stats.AdminStatsModels.MostCommentedRow;
import com.kitchentable.stats.AdminStatsModels.PendingQueueItem;
import com.kitchentable.stats.AdminStatsModels.StatisticsChartData;
import com.kitchentable.stats.AdminStatsModels.StatisticsTablesView;
import com.kitchentable.stats.AdminStatsModels.TopRecipeRow;
import com.kitchentable.user.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class StatisticsService {

    private static final DateTimeFormatter CHART_DAY_FMT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);

    private final UserRepository userRepository;
    private final RecipeRepository recipeRepository;
    private final RatingRepository ratingRepository;
    private final CommentRepository commentRepository;
    private final TimeFormatting timeFormatting;
    private final ZoneId zoneId;
    private final Clock clock;

    public StatisticsService(
            UserRepository userRepository,
            RecipeRepository recipeRepository,
            RatingRepository ratingRepository,
            CommentRepository commentRepository,
            TimeFormatting timeFormatting,
            ZoneId appZoneId,
            Clock appClock
    ) {
        this.userRepository = userRepository;
        this.recipeRepository = recipeRepository;
        this.ratingRepository = ratingRepository;
        this.commentRepository = commentRepository;
        this.timeFormatting = timeFormatting;
        this.zoneId = appZoneId;
        this.clock = appClock;
    }

    @Transactional(readOnly = true)
    public AdminOverviewView loadOverview() {
        long users = userRepository.count();
        long approved = recipeRepository.countByStatus(RecipeStatus.APPROVED);
        long pending = recipeRepository.countByStatus(RecipeStatus.PENDING);
        Instant sevenDaysAgo = clock.instant().minus(7, ChronoUnit.DAYS);
        long comments7d = commentRepository.countByCreatedAtAfter(sevenDaysAgo);

        List<PendingQueueItem> oldest = recipeRepository
                .findTop5ByStatusOrderByCreatedAtAscIdAsc(RecipeStatus.PENDING)
                .stream()
                .map(r -> new PendingQueueItem(
                        r.getId(),
                        r.getTitle(),
                        r.getAuthor().getName(),
                        r.getCategory().getLabel(),
                        timeFormatting.date(r.getCreatedAt()),
                        "/admin/recipes?status=PENDING&q=" + r.getTitle()
                ))
                .toList();

        return new AdminOverviewView(users, approved, pending, comments7d, oldest);
    }

    @Transactional(readOnly = true)
    public StatisticsChartData loadChartData() {
        LocalDate today = clock.instant().atZone(zoneId).toLocalDate();
        LocalDate startDay = today.minusDays(29);
        Instant startInstant = startDay.atStartOfDay(zoneId).toInstant();

        List<DailyCount> submissions = countPerDay(startDay, today, recipeRepository.findCreatedAtSince(startInstant));
        List<DailyCount> comments = countPerDay(startDay, today, commentRepository.findCreatedAtSince(startInstant));

        Map<Integer, Long> ratingMap = new LinkedHashMap<>();
        for (int s = 1; s <= 5; s++) {
            ratingMap.put(s, 0L);
        }
        for (Object[] row : ratingRepository.countGroupedByStars()) {
            int stars = ((Number) row[0]).intValue();
            long count = ((Number) row[1]).longValue();
            ratingMap.put(stars, count);
        }
        List<LabeledCount> ratingDist = ratingMap.entrySet().stream()
                .map(e -> new LabeledCount(e.getKey() + " star" + (e.getKey() == 1 ? "" : "s"), e.getValue()))
                .toList();

        Map<RecipeStatus, Long> statusCounts = new EnumMap<>(RecipeStatus.class);
        for (RecipeStatus st : RecipeStatus.values()) {
            statusCounts.put(st, 0L);
        }
        for (Object[] row : recipeRepository.countGroupedByStatus()) {
            RecipeStatus st = (RecipeStatus) row[0];
            long count = ((Number) row[1]).longValue();
            statusCounts.put(st, count);
        }
        List<LabeledCount> byStatus = List.of(
                new LabeledCount(RecipeStatus.PENDING.getLabel(), statusCounts.get(RecipeStatus.PENDING)),
                new LabeledCount(RecipeStatus.APPROVED.getLabel(), statusCounts.get(RecipeStatus.APPROVED)),
                new LabeledCount(RecipeStatus.REJECTED.getLabel(), statusCounts.get(RecipeStatus.REJECTED))
        );

        return new StatisticsChartData(submissions, comments, ratingDist, byStatus);
    }

    @Transactional(readOnly = true)
    public StatisticsTablesView loadTables() {
        List<TopRecipeRow> topRated = recipeRepository.findTopRatedApproved(PageRequest.of(0, 10)).stream()
                .map(r -> new TopRecipeRow(
                        r.getId(),
                        r.getTitle(),
                        r.getAuthor().getName(),
                        String.format(Locale.US, "%.2f", r.getAverageRating()),
                        r.getRatingCount()
                ))
                .toList();

        List<MostCommentedRow> mostCommented = recipeRepository.findMostCommentedApproved(PageRequest.of(0, 10)).stream()
                .map(r -> new MostCommentedRow(
                        r.getId(),
                        r.getTitle(),
                        r.getAuthor().getName(),
                        r.getCommentCount()
                ))
                .toList();

        Map<RecipeCategory, Map<RecipeStatus, Long>> catCounts = new EnumMap<>(RecipeCategory.class);
        for (RecipeCategory cat : RecipeCategory.values()) {
            catCounts.put(cat, new EnumMap<>(RecipeStatus.class));
        }
        for (Object[] row : recipeRepository.countGroupedByCategoryAndStatus()) {
            RecipeCategory cat = (RecipeCategory) row[0];
            RecipeStatus st = (RecipeStatus) row[1];
            long count = ((Number) row[2]).longValue();
            catCounts.get(cat).put(st, count);
        }

        List<CategoryApprovalRow> breakdown = new ArrayList<>();
        for (RecipeCategory cat : RecipeCategory.values()) {
            Map<RecipeStatus, Long> counts = catCounts.get(cat);
            long approved = counts.getOrDefault(RecipeStatus.APPROVED, 0L);
            long pending = counts.getOrDefault(RecipeStatus.PENDING, 0L);
            long rejected = counts.getOrDefault(RecipeStatus.REJECTED, 0L);
            long total = approved + pending + rejected;
            String rate = total == 0 ? "0%" : Math.round((approved * 100.0) / total) + "%";
            breakdown.add(new CategoryApprovalRow(cat.getLabel(), total, approved, pending, rejected, rate));
        }

        return new StatisticsTablesView(topRated, mostCommented, breakdown);
    }

    private List<DailyCount> countPerDay(LocalDate startDay, LocalDate endDay, List<Instant> instants) {
        Map<LocalDate, Long> buckets = new LinkedHashMap<>();
        for (LocalDate d = startDay; !d.isAfter(endDay); d = d.plusDays(1)) {
            buckets.put(d, 0L);
        }
        for (Instant instant : instants) {
            LocalDate day = instant.atZone(zoneId).toLocalDate();
            if (buckets.containsKey(day)) {
                buckets.put(day, buckets.get(day) + 1L);
            }
        }
        return buckets.entrySet().stream()
                .map(e -> new DailyCount(CHART_DAY_FMT.format(e.getKey()), e.getValue()))
                .toList();
    }
}
