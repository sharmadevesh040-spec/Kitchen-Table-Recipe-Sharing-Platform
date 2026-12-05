package com.kitchentable;

import com.kitchentable.activity.ActivityLogRepository;
import com.kitchentable.config.Messages;
import com.kitchentable.feedback.Comment;
import com.kitchentable.feedback.CommentRepository;
import com.kitchentable.feedback.Rating;
import com.kitchentable.feedback.RatingRepository;
import com.kitchentable.recipe.Recipe;
import com.kitchentable.recipe.RecipeCategory;
import com.kitchentable.recipe.RecipeDifficulty;
import com.kitchentable.recipe.RecipeRepository;
import com.kitchentable.recipe.RecipeStatus;
import com.kitchentable.settings.SettingsForm;
import com.kitchentable.settings.SettingsService;
import com.kitchentable.settings.SystemSettingRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DiscoveryAndFeedbackTests {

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
    private SystemSettingRepository settingRepository;

    @Autowired
    private SettingsService settingsService;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void clean() {
        commentRepository.deleteAll();
        ratingRepository.deleteAll();
        recipeRepository.deleteAll();
        activityLogRepository.deleteAll();
        settingRepository.deleteAll();
        userRepository.deleteAll();
        settingsService.refreshCache();
    }

    @Test
    void discoveryHidesUnapprovedFiltersAndPreservesParamsInPagination() throws Exception {
        User admin = createUser("Admin", "admin@example.com", Role.ADMIN);
        User meera = createUser("Meera Nair", "meera@example.com", Role.USER);
        User rater = createUser("Kabir", "kabir@example.com", Role.USER);

        Recipe r1 = saveRecipe(meera, "100% Real Dal", "Warm spiced lentils", RecipeCategory.MAIN_COURSE, RecipeDifficulty.EASY, 10, 20, RecipeStatus.APPROVED, Instant.now().minusSeconds(300));
        Recipe r2 = saveRecipe(meera, "Quick_Toast", "Crisp toast", RecipeCategory.BREAKFAST, RecipeDifficulty.EASY, 5, 5, RecipeStatus.APPROVED, Instant.now().minusSeconds(200));
        saveRecipe(meera, "Secret Pending", "Not visible yet", RecipeCategory.BREAKFAST, RecipeDifficulty.EASY, 5, 5, RecipeStatus.PENDING, Instant.now().minusSeconds(100));
        saveRecipe(meera, "Rejected Soup", "Should stay hidden", RecipeCategory.MAIN_COURSE, RecipeDifficulty.HARD, 10, 10, RecipeStatus.REJECTED, Instant.now().minusSeconds(50));

        Rating rt = new Rating();
        rt.setRecipe(r1);
        rt.setUser(rater);
        rt.setStars(5);
        ratingRepository.save(rt);

        Comment c = new Comment();
        c.setRecipe(r2);
        c.setUser(rater);
        c.setBody("Crispy!");
        commentRepository.save(c);

        mockMvc.perform(get("/recipes"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("100% Real Dal")))
                .andExpect(content().string(containsString("Quick_Toast")))
                .andExpect(content().string(not(containsString("Secret Pending"))))
                .andExpect(content().string(not(containsString("Rejected Soup"))));

        // Escaped % and _ in search
        mockMvc.perform(get("/recipes").param("q", "100%"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("100% Real Dal")))
                .andExpect(content().string(not(containsString("Quick_Toast"))));

        mockMvc.perform(get("/recipes").param("q", "_"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Quick_Toast")))
                .andExpect(content().string(not(containsString("100% Real Dal"))));

        // Category + maxMinutes filter
        mockMvc.perform(get("/recipes")
                        .param("category", "BREAKFAST")
                        .param("maxMinutes", "15"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Quick_Toast")))
                .andExpect(content().string(not(containsString("100% Real Dal"))));

        // Pagination with pageSize=6 keeps filters in page links
        settingsService.update(new SettingsForm("Kitchen Table", true, false, true, true, 6, 5), admin);
        for (int i = 0; i < 6; i++) {
            saveRecipe(meera, "Breakfast Plate " + i, "Simple morning dish", RecipeCategory.BREAKFAST, RecipeDifficulty.EASY, 5, 5, RecipeStatus.APPROVED, Instant.now().minusSeconds(10 - i));
        }

        mockMvc.perform(get("/recipes").param("category", "BREAKFAST").param("sort", "discussed"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("category=BREAKFAST")))
                .andExpect(content().string(containsString("sort=discussed")))
                .andExpect(content().string(containsString("page=1")));
    }

    @Test
    void pendingAndRejectedVisibilityEnforcedAndXssTitleEscaped() throws Exception {
        User author = createUser("Author", "author@example.com", Role.USER);
        User stranger = createUser("Stranger", "stranger@example.com", Role.USER);
        User admin = createUser("Admin", "admin@example.com", Role.ADMIN);

        Recipe pending = saveRecipe(author, "Draft Curry", "Pending dish", RecipeCategory.MAIN_COURSE, RecipeDifficulty.EASY, 10, 10, RecipeStatus.PENDING, Instant.now());
        Recipe xss = saveRecipe(author, "<script>alert(1)</script>", "Safe summary text", RecipeCategory.SNACK, RecipeDifficulty.EASY, 5, 5, RecipeStatus.APPROVED, Instant.now());

        mockMvc.perform(get("/recipes/" + pending.getId()))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("404 Not Found")));

        mockMvc.perform(get("/recipes/" + pending.getId()).with(user(new AppUserPrincipal(stranger))))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/recipes/" + pending.getId()).with(user(new AppUserPrincipal(author))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Pending")));

        mockMvc.perform(get("/recipes/" + pending.getId()).with(user(new AppUserPrincipal(admin))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Review in recipe queue")));

        mockMvc.perform(get("/recipes/" + xss.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")))
                .andExpect(content().string(not(containsString("<script>alert(1)</script>"))));
    }

    @Test
    void ratingUpsertCommentPermissionsAndDisabledSettingsAreEnforced() throws Exception {
        User admin = createUser("Admin", "admin@example.com", Role.ADMIN);
        User author = createUser("Author", "author@example.com", Role.USER);
        User reader = createUser("Reader", "reader@example.com", Role.USER);
        User other = createUser("Other", "other@example.com", Role.USER);

        Recipe recipe = saveRecipe(author, "Masala Chai", "Spiced tea", RecipeCategory.BEVERAGE, RecipeDifficulty.EASY, 2, 5, RecipeStatus.APPROVED, Instant.now());

        // Own recipe rating forbidden and note shown
        mockMvc.perform(get("/recipes/" + recipe.getId()).with(user(new AppUserPrincipal(author))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("You cannot rate your own recipe.")));

        mockMvc.perform(post("/recipes/" + recipe.getId() + "/rate")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(author)))
                        .param("stars", "5"))
                .andExpect(status().isForbidden());

        // Admin cannot rate or comment
        mockMvc.perform(post("/recipes/" + recipe.getId() + "/rate")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(admin)))
                        .param("stars", "5"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/recipes/" + recipe.getId() + "/comments")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(admin)))
                        .param("body", "Admin comment"))
                .andExpect(status().isForbidden());

        // Reader inserts and updates rating
        mockMvc.perform(post("/recipes/" + recipe.getId() + "/rate")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(reader)))
                        .param("stars", "3"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/recipes/" + recipe.getId()));

        mockMvc.perform(post("/recipes/" + recipe.getId() + "/rate")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(reader)))
                        .param("stars", "5"))
                .andExpect(status().is3xxRedirection());

        assertThat(ratingRepository.count()).isEqualTo(1);
        assertThat(recipeRepository.findById(recipe.getId()).orElseThrow().getAverageRating()).isEqualTo(5.0);

        // Comment length validation (> 1000 rejected) and valid comment posted
        mockMvc.perform(post("/recipes/" + recipe.getId() + "/comments")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(reader)))
                        .param("body", "a".repeat(1001)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("1000")));

        mockMvc.perform(post("/recipes/" + recipe.getId() + "/comments")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(reader)))
                        .param("body", "Warm and comforting."))
                .andExpect(status().is3xxRedirection());

        Comment comment = commentRepository.findByRecipeIdOrderByCreatedAtDescIdDesc(recipe.getId()).get(0);

        // Other user cannot delete reader's comment; reader or admin can
        mockMvc.perform(post("/comments/" + comment.getId() + "/delete")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(other))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/comments/" + comment.getId() + "/delete")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(reader))))
                .andExpect(status().is3xxRedirection());
        assertThat(commentRepository.count()).isZero();

        // Disabled ratings & comments hide forms and refuse POST
        settingsService.update(new SettingsForm("Kitchen Table", true, false, false, false, 12, 5), admin);

        mockMvc.perform(get("/recipes/" + recipe.getId()).with(user(new AppUserPrincipal(other))))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Save rating"))))
                .andExpect(content().string(not(containsString("Post comment"))));

        mockMvc.perform(post("/recipes/" + recipe.getId() + "/rate")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(other)))
                        .param("stars", "4"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/recipes/" + recipe.getId() + "/comments")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(other)))
                        .param("body", "Blocked comment"))
                .andExpect(status().isForbidden());
    }

    private User createUser(String name, String email, Role role) {
        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("Cook@12345"));
        user.setRole(role);
        user.setEnabled(true);
        return userRepository.save(user);
    }

    private Recipe saveRecipe(
            User author,
            String title,
            String summary,
            RecipeCategory category,
            RecipeDifficulty difficulty,
            int prep,
            int cook,
            RecipeStatus status,
            Instant createdAt
    ) {
        Recipe recipe = new Recipe();
        recipe.setAuthor(author);
        recipe.setTitle(title);
        recipe.setSummary(summary);
        recipe.setCategory(category);
        recipe.setDifficulty(difficulty);
        recipe.setPrepMinutes(prep);
        recipe.setCookMinutes(cook);
        recipe.setServings(2);
        recipe.setIngredientsText("1 cup base\n1 tsp spice");
        recipe.setInstructionsText("Mix well.\nCook through.");
        recipe.setStatus(status);
        recipe.setCreatedAt(createdAt);
        recipe.setUpdatedAt(createdAt);
        return recipeRepository.save(recipe);
    }
}
