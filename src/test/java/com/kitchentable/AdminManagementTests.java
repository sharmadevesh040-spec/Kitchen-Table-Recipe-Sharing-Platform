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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdminManagementTests {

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
    void adminUserCrudGuardsAndCascadingDeleteWork() throws Exception {
        User admin = createUser("Primary Admin", "admin@example.com", Role.ADMIN, true);

        // Create user
        mockMvc.perform(post("/admin/users/new")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(admin)))
                        .param("name", "Ananya Rao")
                        .param("email", "Ananya@Example.com")
                        .param("role", "USER")
                        .param("password", "Cook@12345")
                        .param("enabled", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/users"))
                .andExpect(flash().attribute("successMessage", Messages.userCreated("Ananya Rao")));

        User ananya = userRepository.findByEmailIgnoreCase("ananya@example.com").orElseThrow();

        // Duplicate email rejected case-insensitively
        mockMvc.perform(post("/admin/users/new")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(admin)))
                        .param("name", "Other")
                        .param("email", "ANANYA@EXAMPLE.COM")
                        .param("role", "USER")
                        .param("password", "Cook@12345")
                        .param("enabled", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(Messages.EMAIL_ALREADY_IN_USE)));

        // Update user without changing password
        String originalHash = ananya.getPasswordHash();
        mockMvc.perform(post("/admin/users/" + ananya.getId() + "/edit")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(admin)))
                        .param("name", "Ananya K Rao")
                        .param("email", "ananya@example.com")
                        .param("role", "USER")
                        .param("password", "")
                        .param("enabled", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("successMessage", Messages.userUpdated("Ananya K Rao")));

        User updated = userRepository.findById(ananya.getId()).orElseThrow();
        assertThat(updated.getPasswordHash()).isEqualTo(originalHash);

        // Self-delete guard
        mockMvc.perform(post("/admin/users/" + admin.getId() + "/delete")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(admin))))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("errorMessage", Messages.SELF_DELETE_FORBIDDEN));
        assertThat(userRepository.findById(admin.getId())).isPresent();

        // Last enabled admin guard (demote / disable)
        mockMvc.perform(post("/admin/users/" + admin.getId() + "/edit")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(admin)))
                        .param("name", "Primary Admin")
                        .param("email", "admin@example.com")
                        .param("role", "USER")
                        .param("password", "")
                        .param("enabled", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(Messages.LAST_ADMIN_GUARD)));

        mockMvc.perform(post("/admin/users/" + admin.getId() + "/edit")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(admin)))
                        .param("name", "Primary Admin")
                        .param("email", "admin@example.com")
                        .param("role", "ADMIN")
                        .param("password", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(Messages.LAST_ADMIN_GUARD)));

        assertThat(userRepository.findById(admin.getId()).orElseThrow().isEnabled()).isTrue();
        assertThat(userRepository.findById(admin.getId()).orElseThrow().getRole()).isEqualTo(Role.ADMIN);

        // Delete user removes authored recipes, ratings, and comments
        Recipe r1 = createRecipe(updated, "Poha", RecipeStatus.APPROVED);
        Recipe r2 = createRecipe(updated, "Upma", RecipeStatus.PENDING);
        Recipe adminRecipe = createRecipe(admin, "Chai", RecipeStatus.APPROVED);

        Rating rating = new Rating();
        rating.setRecipe(adminRecipe);
        rating.setUser(updated);
        rating.setStars(5);
        ratingRepository.save(rating);

        Comment comment = new Comment();
        comment.setRecipe(r1);
        comment.setUser(admin);
        comment.setBody("Nice");
        commentRepository.save(comment);

        mockMvc.perform(post("/admin/users/" + updated.getId() + "/delete")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(admin))))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("successMessage", Messages.userDeleted("Ananya K Rao", 2)));

        assertThat(userRepository.findById(updated.getId())).isEmpty();
        assertThat(recipeRepository.findByAuthorId(updated.getId())).isEmpty();
        assertThat(ratingRepository.count()).isZero();
        assertThat(commentRepository.count()).isZero();
        assertThat(recipeRepository.findById(r2.getId())).isEmpty();
    }

    @Test
    void adminRecipeModerationTransitionsAndValidationWork() throws Exception {
        User admin = createUser("Admin", "admin@example.com", Role.ADMIN, true);
        User cook = createUser("Cook", "cook@example.com", Role.USER, true);
        Recipe dal = createRecipe(cook, "Dal tadka", RecipeStatus.PENDING);

        // Reject without reason or short reason refused
        mockMvc.perform(post("/admin/recipes/" + dal.getId() + "/reject")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(admin)))
                        .param("reason", "no"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("errorMessage", Messages.REJECTION_REASON_REQUIRED));
        assertThat(recipeRepository.findById(dal.getId()).orElseThrow().getStatus()).isEqualTo(RecipeStatus.PENDING);

        // Approve PENDING -> APPROVED
        mockMvc.perform(post("/admin/recipes/" + dal.getId() + "/approve")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(admin))))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("successMessage", Messages.recipeApproved("Dal tadka")));
        assertThat(recipeRepository.findById(dal.getId()).orElseThrow().getStatus()).isEqualTo(RecipeStatus.APPROVED);

        // Invalid transition APPROVED -> APPROVED refused
        mockMvc.perform(post("/admin/recipes/" + dal.getId() + "/approve")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(admin))))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("errorMessage", Messages.INVALID_STATUS_TRANSITION));

        // Pull back APPROVED -> REJECTED with valid reason
        mockMvc.perform(post("/admin/recipes/" + dal.getId() + "/reject")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(admin)))
                        .param("reason", "Add salt measurements to ingredients."))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("successMessage", Messages.recipeRejected("Dal tadka")));
        Recipe rejected = recipeRepository.findById(dal.getId()).orElseThrow();
        assertThat(rejected.getStatus()).isEqualTo(RecipeStatus.REJECTED);
        assertThat(rejected.getRejectionReason()).isEqualTo("Add salt measurements to ingredients.");

        // Invalid transition REJECTED -> REJECTED refused
        mockMvc.perform(post("/admin/recipes/" + dal.getId() + "/reject")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(admin)))
                        .param("reason", "Another reason here"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("errorMessage", Messages.INVALID_STATUS_TRANSITION));
    }

    @Test
    void adminSettingsRejectsInvalidValuesAndAppliesValidChanges() throws Exception {
        User admin = createUser("Admin", "admin@example.com", Role.ADMIN, true);

        mockMvc.perform(post("/admin/settings")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(admin)))
                        .param("siteName", "X")
                        .param("recipesPageSize", "99")
                        .param("recipesMaxPhotos", "0"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("between 2 and 40")))
                .andExpect(content().string(containsString("between 6 and 48")))
                .andExpect(content().string(containsString("between 1 and 8")));

        assertThat(settingsService.current().siteName()).isEqualTo("Kitchen Table");

        mockMvc.perform(post("/admin/settings")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(admin)))
                        .param("siteName", "Pantry Notes")
                        .param("recipesPageSize", "18")
                        .param("recipesMaxPhotos", "4")
                        .param("ratingsEnabled", "true")
                        .param("commentsEnabled", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("successMessage", Messages.SETTINGS_UPDATED));

        mockMvc.perform(get("/recipes"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Pantry Notes")));
    }

    private User createUser(String name, String email, Role role, boolean enabled) {
        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("Admin@12345"));
        user.setRole(role);
        user.setEnabled(enabled);
        return userRepository.save(user);
    }

    private Recipe createRecipe(User author, String title, RecipeStatus status) {
        Recipe recipe = new Recipe();
        recipe.setAuthor(author);
        recipe.setTitle(title);
        recipe.setSummary("Simple homemade recipe with clear steps.");
        recipe.setCategory(RecipeCategory.MAIN_COURSE);
        recipe.setDifficulty(RecipeDifficulty.EASY);
        recipe.setPrepMinutes(10);
        recipe.setCookMinutes(20);
        recipe.setServings(2);
        recipe.setIngredientsText("1 cup lentils\n2 cups water");
        recipe.setInstructionsText("Rinse lentils.\nCook until soft.");
        recipe.setStatus(status);
        return recipeRepository.save(recipe);
    }
}
