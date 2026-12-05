package com.kitchentable;

import com.kitchentable.activity.ActivityLogRepository;
import com.kitchentable.activity.ActivityService;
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
import com.kitchentable.user.AppUserPrincipal;
import com.kitchentable.user.Role;
import com.kitchentable.user.User;
import com.kitchentable.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdminStatsAndActivityTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RecipeRepository recipeRepository;

    @Autowired
    private RatingRepository ratingRepository;

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private ActivityService activityService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void clean() {
        commentRepository.deleteAll();
        ratingRepository.deleteAll();
        recipeRepository.deleteAll();
        activityLogRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void adminOverviewShowsCountsAndOldestFivePendingRecipes() throws Exception {
        User admin = createUser("Admin", "admin@example.com", Role.ADMIN);
        User cook = createUser("Cook", "cook@example.com", Role.USER);

        Recipe approved = createRecipe(cook, "Approved Dish", RecipeCategory.MAIN_COURSE, RecipeStatus.APPROVED, Instant.now().minus(2, ChronoUnit.DAYS));
        for (int i = 1; i <= 6; i++) {
            createRecipe(cook, "Pending #" + i, RecipeCategory.SNACK, RecipeStatus.PENDING, Instant.now().minus(10 - i, ChronoUnit.HOURS));
        }

        Comment recent = new Comment();
        recent.setRecipe(approved);
        recent.setUser(cook);
        recent.setBody("Fresh comment");
        recent.setCreatedAt(Instant.now().minus(1, ChronoUnit.DAYS));
        commentRepository.save(recent);

        Comment old = new Comment();
        old.setRecipe(approved);
        old.setUser(admin);
        old.setBody("Old comment");
        old.setCreatedAt(Instant.now().minus(14, ChronoUnit.DAYS));
        commentRepository.save(old);

        mockMvc.perform(get("/admin").with(user(new AppUserPrincipal(admin))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Pending #1")))
                .andExpect(content().string(containsString("Pending #5")))
                .andExpect(content().string(not(containsString("Pending #6"))))
                .andExpect(content().string(containsString("Review")));
    }

    @Test
    void statisticsPageAndJsonDataReturnZeroFilledSeriesAndTables() throws Exception {
        User admin = createUser("Admin", "admin@example.com", Role.ADMIN);
        User u1 = createUser("U1", "u1@example.com", Role.USER);
        User u2 = createUser("U2", "u2@example.com", Role.USER);

        Recipe twoRated = createRecipe(u1, "Top Rated Curry", RecipeCategory.MAIN_COURSE, RecipeStatus.APPROVED, Instant.now());
        Recipe oneRated = createRecipe(u1, "Single Rating Dish", RecipeCategory.BREAKFAST, RecipeStatus.APPROVED, Instant.now());
        createRecipe(u2, "Pending Dessert", RecipeCategory.DESSERT, RecipeStatus.PENDING, Instant.now());

        addRating(u2, twoRated, 5);
        addRating(admin, twoRated, 4);
        addRating(u2, oneRated, 5);

        Comment comment = new Comment();
        comment.setRecipe(twoRated);
        comment.setUser(u2);
        comment.setBody("Rich and balanced.");
        commentRepository.save(comment);

        mockMvc.perform(get("/admin/statistics").with(user(new AppUserPrincipal(admin))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Top Rated Curry")))
                .andExpect(content().string(not(containsString("Single Rating Dish"))))
                .andExpect(content().string(containsString("Main course")))
                .andExpect(content().string(containsString("100%")));

        mockMvc.perform(get("/admin/statistics/data").with(user(new AppUserPrincipal(admin))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.submissionsPerDay", hasSize(30)))
                .andExpect(jsonPath("$.commentsPerDay", hasSize(30)))
                .andExpect(jsonPath("$.ratingDistribution", hasSize(5)))
                .andExpect(jsonPath("$.recipesByStatus", hasSize(3)));
    }

    @Test
    void activityPageAndSseEndpointAreAdminOnlyAndRenderRecentEvents() throws Exception {
        User admin = createUser("Admin", "admin@example.com", Role.ADMIN);
        User cook = createUser("Cook", "cook@example.com", Role.USER);

        activityService.record(ActivityType.USER_REGISTERED, cook, null, "Registered account");

        mockMvc.perform(get("/admin/activity/stream"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));

        mockMvc.perform(get("/admin/activity/stream").with(user(new AppUserPrincipal(cook))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/activity").with(user(new AppUserPrincipal(admin))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("User registered")))
                .andExpect(content().string(containsString("Cook")));

        mockMvc.perform(get("/admin/activity/stream").with(user(new AppUserPrincipal(admin))))
                .andExpect(status().isOk());
    }

    private User createUser(String name, String email, Role role) {
        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("Pass@12345"));
        user.setRole(role);
        user.setEnabled(true);
        return userRepository.save(user);
    }

    private Recipe createRecipe(User author, String title, RecipeCategory category, RecipeStatus status, Instant createdAt) {
        Recipe recipe = new Recipe();
        recipe.setAuthor(author);
        recipe.setTitle(title);
        recipe.setSummary("Simple homemade recipe with clear steps.");
        recipe.setCategory(category);
        recipe.setDifficulty(RecipeDifficulty.EASY);
        recipe.setPrepMinutes(10);
        recipe.setCookMinutes(20);
        recipe.setServings(2);
        recipe.setIngredientsText("1 cup lentils\n2 cups water");
        recipe.setInstructionsText("Rinse lentils.\nSimmer until done.");
        recipe.setStatus(status);
        recipe.setCreatedAt(createdAt);
        recipe.setUpdatedAt(createdAt);
        return recipeRepository.save(recipe);
    }

    private void addRating(User user, Recipe recipe, int stars) {
        Rating rating = new Rating();
        rating.setUser(user);
        rating.setRecipe(recipe);
        rating.setStars(stars);
        ratingRepository.save(rating);
    }
}
