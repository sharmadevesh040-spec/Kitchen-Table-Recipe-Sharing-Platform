package com.kitchentable.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kitchentable.activity.ActivityLog;
import com.kitchentable.activity.ActivityLogRepository;
import com.kitchentable.activity.ActivityType;
import com.kitchentable.feedback.Comment;
import com.kitchentable.feedback.CommentRepository;
import com.kitchentable.feedback.Rating;
import com.kitchentable.feedback.RatingRepository;
import com.kitchentable.recipe.Recipe;
import com.kitchentable.recipe.RecipeCategory;
import com.kitchentable.recipe.RecipeDifficulty;
import com.kitchentable.recipe.RecipeRepository;
import com.kitchentable.recipe.RecipeStatus;
import com.kitchentable.user.Role;
import com.kitchentable.user.User;
import com.kitchentable.user.UserRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

@Component
public class SeedDataInitializer implements ApplicationRunner {

    private static final String[] SAMPLE_COMMENTS = {
            "Used less chilli, still great.",
            "Crisp edges when cooked on a cast-iron pan.",
            "Added a squeeze of lemon right before serving.",
            "Made this for Sunday lunch and everyone asked for seconds.",
            "Followed the exact measurements and the texture came out right.",
            "Swapped in toasted cashews and loved the crunch.",
            "Simple pantry ingredients and very clear steps.",
            "Doubled the batch for guests and it worked cleanly.",
            "Letting it rest for five minutes made a big difference.",
            "Warm, comforting, and easy to pull together on a weeknight."
    };

    private final AppProperties appProperties;
    private final UserRepository userRepository;
    private final RecipeRepository recipeRepository;
    private final RatingRepository ratingRepository;
    private final CommentRepository commentRepository;
    private final ActivityLogRepository activityLogRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public SeedDataInitializer(
            AppProperties appProperties,
            UserRepository userRepository,
            RecipeRepository recipeRepository,
            RatingRepository ratingRepository,
            CommentRepository commentRepository,
            ActivityLogRepository activityLogRepository,
            PasswordEncoder passwordEncoder,
            ObjectMapper objectMapper,
            Clock appClock
    ) {
        this.appProperties = appProperties;
        this.userRepository = userRepository;
        this.recipeRepository = recipeRepository;
        this.ratingRepository = ratingRepository;
        this.commentRepository = commentRepository;
        this.activityLogRepository = activityLogRepository;
        this.passwordEncoder = passwordEncoder;
        this.objectMapper = objectMapper;
        this.clock = appClock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!appProperties.getSeed().isEnabled() || userRepository.count() > 0) {
            return;
        }
        seedAll();
    }

    public void seedAll() {
        Instant now = clock.instant();
        Random random = new Random(42L);

        String adminRawPassword = appProperties.getSeed().getAdminPassword();
        if (adminRawPassword == null || adminRawPassword.isBlank()) {
            adminRawPassword = "Admin@12345";
        }

        User admin = createUser("Kitchen Admin", "admin@kitchentable.test", adminRawPassword, Role.ADMIN, now.minus(30, ChronoUnit.DAYS));
        String cookPasswordHash = passwordEncoder.encode("Cook@12345");
        List<User> cooks = List.of(
                createUserWithHash("Ananya Rao", "ananya@kitchentable.test", cookPasswordHash, Role.USER, now.minus(29, ChronoUnit.DAYS)),
                createUserWithHash("Kabir Mehta", "kabir@kitchentable.test", cookPasswordHash, Role.USER, now.minus(28, ChronoUnit.DAYS)),
                createUserWithHash("Meera Nair", "meera@kitchentable.test", cookPasswordHash, Role.USER, now.minus(27, ChronoUnit.DAYS)),
                createUserWithHash("Rohan Kapoor", "rohan@kitchentable.test", cookPasswordHash, Role.USER, now.minus(26, ChronoUnit.DAYS)),
                createUserWithHash("Priya Iyer", "priya@kitchentable.test", cookPasswordHash, Role.USER, now.minus(25, ChronoUnit.DAYS))
        );

        List<ActivityLog> logs = new ArrayList<>();
        for (User cook : cooks) {
            logs.add(buildLog(ActivityType.USER_REGISTERED, cook, null, "Registered account", cook.getCreatedAt()));
        }

        List<SeedRecipeSpec> specs = loadRecipeSpecs();
        List<Recipe> approvedRecipes = new ArrayList<>();

        for (SeedRecipeSpec spec : specs) {
            User author = cooks.get(spec.authorIndex());
            int daysAgo = 1 + random.nextInt(28);
            int hoursOffset = random.nextInt(18);
            Instant createdAt = now.minus(daysAgo, ChronoUnit.DAYS).minus(hoursOffset, ChronoUnit.HOURS);

            Recipe recipe = new Recipe();
            recipe.setTitle(spec.title());
            recipe.setSummary(spec.summary());
            recipe.setCategory(RecipeCategory.valueOf(spec.category()));
            recipe.setDifficulty(RecipeDifficulty.valueOf(spec.difficulty()));
            recipe.setPrepMinutes(spec.prepMinutes());
            recipe.setCookMinutes(spec.cookMinutes());
            recipe.setServings(spec.servings());
            recipe.setIngredientsText(String.join("\n", spec.ingredients()));
            recipe.setInstructionsText(String.join("\n", spec.instructions()));
            recipe.setAuthor(author);
            recipe.setCreatedAt(createdAt);

            RecipeStatus status = RecipeStatus.valueOf(spec.status());
            recipe.setStatus(status);
            recipe.setRejectionReason(spec.rejectionReason());
            if (status == RecipeStatus.APPROVED || status == RecipeStatus.REJECTED) {
                Instant reviewedAt = createdAt.plus(4, ChronoUnit.HOURS);
                recipe.setReviewedAt(reviewedAt);
                recipe.setReviewedBy(admin);
                recipe.setUpdatedAt(reviewedAt);
            } else {
                recipe.setUpdatedAt(createdAt);
            }

            Recipe saved = recipeRepository.save(recipe);
            logs.add(buildLog(ActivityType.RECIPE_SUBMITTED, author, saved, "Submitted recipe", createdAt));
            if (status == RecipeStatus.APPROVED) {
                approvedRecipes.add(saved);
                logs.add(buildLog(ActivityType.RECIPE_APPROVED, admin, saved, "Approved recipe", saved.getReviewedAt()));
            } else if (status == RecipeStatus.REJECTED) {
                logs.add(buildLog(ActivityType.RECIPE_REJECTED, admin, saved, "Rejected: " + saved.getRejectionReason(), saved.getReviewedAt()));
            }
        }

        for (Recipe recipe : approvedRecipes) {
            List<User> nonAuthors = cooks.stream()
                    .filter(c -> !c.getId().equals(recipe.getAuthor().getId()))
                    .toList();

            int ratingCount = 2 + random.nextInt(nonAuthors.size() - 1);
            List<User> raters = pickDistinct(nonAuthors, ratingCount, random);
            for (User rater : raters) {
                int stars = 3 + random.nextInt(3); // 3, 4, or 5
                Instant ratedAt = randomTimeAfter(recipe.getReviewedAt(), now, random);
                Rating rating = new Rating();
                rating.setUser(rater);
                rating.setRecipe(recipe);
                rating.setStars(stars);
                rating.setCreatedAt(ratedAt);
                rating.setUpdatedAt(ratedAt);
                ratingRepository.save(rating);
                logs.add(buildLog(ActivityType.RATING_ADDED, rater, recipe, "Rated " + stars + "/5", ratedAt));
            }

            int commentCount = 1 + random.nextInt(3);
            List<User> commenters = pickDistinct(nonAuthors, commentCount, random);
            for (User commenter : commenters) {
                Instant commentedAt = randomTimeAfter(recipe.getReviewedAt(), now, random);
                String body = SAMPLE_COMMENTS[random.nextInt(SAMPLE_COMMENTS.length)];
                Comment comment = new Comment();
                comment.setUser(commenter);
                comment.setRecipe(recipe);
                comment.setBody(body);
                comment.setCreatedAt(commentedAt);
                commentRepository.save(comment);
                logs.add(buildLog(ActivityType.COMMENT_ADDED, commenter, recipe, "Posted a comment", commentedAt));
            }
        }

        activityLogRepository.saveAll(logs);
    }

    private User createUser(String name, String email, String rawPassword, Role role, Instant createdAt) {
        return createUserWithHash(name, email, passwordEncoder.encode(rawPassword), role, createdAt);
    }

    private User createUserWithHash(String name, String email, String hash, Role role, Instant createdAt) {
        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPasswordHash(hash);
        user.setRole(role);
        user.setEnabled(true);
        user.setCreatedAt(createdAt);
        return userRepository.save(user);
    }

    private List<SeedRecipeSpec> loadRecipeSpecs() {
        ClassPathResource resource = new ClassPathResource("seed/recipes.json");
        try (InputStream is = resource.getInputStream()) {
            return objectMapper.readValue(is, new TypeReference<>() {
            });
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to load seed recipes", ex);
        }
    }

    private static List<User> pickDistinct(List<User> pool, int count, Random random) {
        List<User> copy = new ArrayList<>(pool);
        for (int i = copy.size() - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            User tmp = copy.get(i);
            copy.set(i, copy.get(j));
            copy.set(j, tmp);
        }
        return copy.subList(0, Math.min(count, copy.size()));
    }

    private static Instant randomTimeAfter(Instant start, Instant now, Random random) {
        long startSec = start.getEpochSecond();
        long endSec = Math.max(startSec + 60, now.getEpochSecond() - 60);
        long span = endSec - startSec;
        long offset = span <= 1 ? 0 : (long) (random.nextDouble() * span);
        return Instant.ofEpochSecond(startSec + offset);
    }

    private static ActivityLog buildLog(
            ActivityType type,
            User actor,
            Recipe recipe,
            String details,
            Instant createdAt
    ) {
        ActivityLog log = new ActivityLog();
        log.setType(type);
        log.setActorId(actor != null ? actor.getId() : null);
        log.setActorName(actor != null ? actor.getName() : "System");
        log.setRecipeId(recipe != null ? recipe.getId() : null);
        log.setRecipeTitle(recipe != null ? recipe.getTitle() : null);
        log.setDetails(details);
        log.setCreatedAt(createdAt);
        return log;
    }

    private record SeedRecipeSpec(
            String title,
            String summary,
            String category,
            String difficulty,
            int prepMinutes,
            int cookMinutes,
            int servings,
            int authorIndex,
            String status,
            String rejectionReason,
            List<String> ingredients,
            List<String> instructions
    ) {
    }
}
