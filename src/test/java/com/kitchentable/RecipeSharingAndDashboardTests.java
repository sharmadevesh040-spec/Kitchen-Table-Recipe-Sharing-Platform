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
import com.kitchentable.recipe.RecipePhoto;
import com.kitchentable.recipe.RecipePhotoRepository;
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
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RecipeSharingAndDashboardTests {

    @TempDir
    static Path tempUploadDir;

    @DynamicPropertySource
    static void registerUploadDir(DynamicPropertyRegistry registry) {
        registry.add("app.upload-dir", () -> tempUploadDir.toAbsolutePath().toString());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RecipeRepository recipeRepository;

    @Autowired
    private RecipePhotoRepository photoRepository;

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

    private static final byte[] VALID_PNG = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D
    };

    private static final byte[] VALID_JPEG = new byte[]{
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10
    };

    @BeforeEach
    void clean() {
        commentRepository.deleteAll();
        ratingRepository.deleteAll();
        photoRepository.deleteAll();
        recipeRepository.deleteAll();
        activityLogRepository.deleteAll();
        settingRepository.deleteAll();
        userRepository.deleteAll();
        settingsService.refreshCache();
    }

    @Test
    void sharingCreatesPendingOrApprovedWithValidPhotosAndServesWithNosniff() throws Exception {
        User cook = createUser("Cook", "cook@example.com", Role.USER);

        MockMultipartFile photo1 = new MockMultipartFile("photos", "../../evil.png", "image/png", VALID_PNG);
        MockMultipartFile photo2 = new MockMultipartFile("photos", "dish.jpg", "image/jpeg", VALID_JPEG);

        mockMvc.perform(multipart("/recipes/new")
                        .file(photo1)
                        .file(photo2)
                        .with(csrf())
                        .with(user(new AppUserPrincipal(cook)))
                        .param("title", "Tomato Soup")
                        .param("summary", "Warm roasted tomato soup with basil and black pepper.")
                        .param("category", "MAIN_COURSE")
                        .param("difficulty", "EASY")
                        .param("prepMinutes", "10")
                        .param("cookMinutes", "25")
                        .param("servings", "4")
                        .param("ingredients", "4 ripe tomatoes\n1 tbsp olive oil")
                        .param("instructions", "Roast the tomatoes.\nBlend until smooth."))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/my/recipes"));

        List<Recipe> savedRecipes = recipeRepository.findByAuthorId(cook.getId());
        assertThat(savedRecipes).hasSize(1);
        Recipe saved = savedRecipes.get(0);
        assertThat(saved.getStatus()).isEqualTo(RecipeStatus.PENDING);

        List<RecipePhoto> photos = photoRepository.findByRecipeIdOrderByPositionAscIdAsc(saved.getId());
        assertThat(photos).hasSize(2);
        for (RecipePhoto p : photos) {
            assertThat(p.getStoredFileName()).doesNotContain("..");
            Path fileOnDisk = tempUploadDir.resolve(p.getStoredFileName()).normalize();
            assertThat(fileOnDisk.startsWith(tempUploadDir.toAbsolutePath().normalize())).isTrue();
            assertThat(Files.exists(fileOnDisk)).isTrue();
        }

        mockMvc.perform(get("/uploads/" + photos.get(0).getStoredFileName()))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        User admin = createUser("Admin", "admin@example.com", Role.ADMIN);
        settingsService.update(new SettingsForm("Kitchen Table", true, true, true, true, 12, 5), admin);

        mockMvc.perform(multipart("/recipes/new")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(cook)))
                        .param("title", "Quick Poha")
                        .param("summary", "Light flattened rice breakfast cooked with peanuts.")
                        .param("category", "BREAKFAST")
                        .param("difficulty", "EASY")
                        .param("prepMinutes", "5")
                        .param("cookMinutes", "10")
                        .param("servings", "2")
                        .param("ingredients", "2 cups poha\n1 onion")
                        .param("instructions", "Rinse poha.\nSaute onions and mix."))
                .andExpect(status().is3xxRedirection());

        Recipe autoApproved = recipeRepository.findByAuthorId(cook.getId()).stream()
                .filter(r -> r.getTitle().equals("Quick Poha"))
                .findFirst().orElseThrow();
        assertThat(autoApproved.getStatus()).isEqualTo(RecipeStatus.APPROVED);
    }

    @Test
    void photoValidationRejectsFakePngOversizeAndTooManyPhotos() throws Exception {
        User cook = createUser("Cook", "cook@example.com", Role.USER);
        User admin = createUser("Admin", "admin@example.com", Role.ADMIN);
        settingsService.update(new SettingsForm("Kitchen Table", true, false, true, true, 12, 2), admin);

        MockMultipartFile fakePng = new MockMultipartFile("photos", "fake.png", "image/png", "not-a-png".getBytes());
        mockMvc.perform(multipart("/recipes/new")
                        .file(fakePng)
                        .with(csrf())
                        .with(user(new AppUserPrincipal(cook)))
                        .param("title", "Fake Photo Dish")
                        .param("summary", "Testing fake image signature rejection.")
                        .param("category", "SNACK")
                        .param("difficulty", "EASY")
                        .param("prepMinutes", "5")
                        .param("cookMinutes", "5")
                        .param("servings", "1")
                        .param("ingredients", "1 cup flour\n1 cup water")
                        .param("instructions", "Mix together.\nCook on pan."))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(Messages.PHOTO_INVALID_TYPE)));

        byte[] oversize = new byte[5 * 1024 * 1024 + 10];
        System.arraycopy(VALID_PNG, 0, oversize, 0, VALID_PNG.length);
        MockMultipartFile tooBig = new MockMultipartFile("photos", "big.png", "image/png", oversize);
        mockMvc.perform(multipart("/recipes/new")
                        .file(tooBig)
                        .with(csrf())
                        .with(user(new AppUserPrincipal(cook)))
                        .param("title", "Big Photo Dish")
                        .param("summary", "Testing oversized image rejection.")
                        .param("category", "SNACK")
                        .param("difficulty", "EASY")
                        .param("prepMinutes", "5")
                        .param("cookMinutes", "5")
                        .param("servings", "1")
                        .param("ingredients", "1 cup flour\n1 cup water")
                        .param("instructions", "Mix together.\nCook on pan."))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(Messages.PHOTO_TOO_LARGE)));

        MockMultipartFile p1 = new MockMultipartFile("photos", "a.png", "image/png", VALID_PNG);
        MockMultipartFile p2 = new MockMultipartFile("photos", "b.png", "image/png", VALID_PNG);
        MockMultipartFile p3 = new MockMultipartFile("photos", "c.png", "image/png", VALID_PNG);
        mockMvc.perform(multipart("/recipes/new")
                        .file(p1).file(p2).file(p3)
                        .with(csrf())
                        .with(user(new AppUserPrincipal(cook)))
                        .param("title", "Too Many Photos")
                        .param("summary", "Testing max photo count limit.")
                        .param("category", "SNACK")
                        .param("difficulty", "EASY")
                        .param("prepMinutes", "5")
                        .param("cookMinutes", "5")
                        .param("servings", "1")
                        .param("ingredients", "1 cup flour\n1 cup water")
                        .param("instructions", "Mix together.\nCook on pan."))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(Messages.tooManyPhotos(2))));

        mockMvc.perform(post("/recipes/new")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(cook)))
                        .requestAttr("jakarta.servlet.error.exception", new MaxUploadSizeExceededException(5_000_000)))
                .andExpect(status().isOk());
    }

    @Test
    void editApprovedReturnsToPendingAndDeleteRemovesFilesAndChildRows() throws Exception {
        User owner = createUser("Owner", "owner@example.com", Role.USER);
        User other = createUser("Other", "other@example.com", Role.USER);

        MockMultipartFile photo = new MockMultipartFile("photos", "cover.png", "image/png", VALID_PNG);
        mockMvc.perform(multipart("/recipes/new")
                        .file(photo)
                        .with(csrf())
                        .with(user(new AppUserPrincipal(owner)))
                        .param("title", "Herb Rice")
                        .param("summary", "Fragrant steamed rice tossed with fresh coriander.")
                        .param("category", "SIDE_DISH")
                        .param("difficulty", "EASY")
                        .param("prepMinutes", "5")
                        .param("cookMinutes", "15")
                        .param("servings", "3")
                        .param("ingredients", "1 cup basmati rice\n2 tbsp coriander")
                        .param("instructions", "Cook rice.\nFold in herbs."))
                .andExpect(status().is3xxRedirection());

        Recipe recipe = recipeRepository.findByAuthorId(owner.getId()).get(0);
        recipe.setStatus(RecipeStatus.APPROVED);
        recipeRepository.save(recipe);

        RecipePhoto savedPhoto = photoRepository.findByRecipeIdOrderByPositionAscIdAsc(recipe.getId()).get(0);
        Path photoPath = tempUploadDir.resolve(savedPhoto.getStoredFileName()).normalize();
        assertThat(Files.exists(photoPath)).isTrue();

        Rating rating = new Rating();
        rating.setRecipe(recipe);
        rating.setUser(other);
        rating.setStars(5);
        ratingRepository.save(rating);

        Comment comment = new Comment();
        comment.setRecipe(recipe);
        comment.setUser(other);
        comment.setBody("Great side dish");
        commentRepository.save(comment);

        mockMvc.perform(get("/recipes/" + recipe.getId() + "/edit")
                        .with(user(new AppUserPrincipal(other))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/recipes/" + recipe.getId() + "/delete")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(other))))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/recipes/" + recipe.getId() + "/edit")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(owner)))
                        .param("title", "Herb Rice Updated")
                        .param("summary", "Updated fragrant steamed rice tossed with coriander.")
                        .param("category", "SIDE_DISH")
                        .param("difficulty", "EASY")
                        .param("prepMinutes", "5")
                        .param("cookMinutes", "15")
                        .param("servings", "3")
                        .param("ingredients", "1 cup basmati rice\n2 tbsp coriander")
                        .param("instructions", "Cook rice.\nFold in herbs."))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/my/recipes"));

        Recipe edited = recipeRepository.findById(recipe.getId()).orElseThrow();
        assertThat(edited.getStatus()).isEqualTo(RecipeStatus.PENDING);

        mockMvc.perform(post("/recipes/" + recipe.getId() + "/delete")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(owner))))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/my/recipes"));

        assertThat(recipeRepository.findById(recipe.getId())).isEmpty();
        assertThat(photoRepository.findByRecipeIdOrderByPositionAscIdAsc(recipe.getId())).isEmpty();
        assertThat(ratingRepository.count()).isZero();
        assertThat(commentRepository.count()).isZero();
        assertThat(Files.exists(photoPath)).isFalse();
    }

    @Test
    void userDashboardShowsOwnersCountsAverageAndFeedbackOnly() throws Exception {
        User owner = createUser("Meera", "meera@example.com", Role.USER);
        User other = createUser("Kabir", "kabir@example.com", Role.USER);
        User rater = createUser("Rater", "rater@example.com", Role.USER);

        Recipe approved = createRecipeEntity(owner, "Approved Curry", RecipeStatus.APPROVED, null);
        createRecipeEntity(owner, "Pending Soup", RecipeStatus.PENDING, null);
        createRecipeEntity(owner, "Rejected Bread", RecipeStatus.REJECTED, "Needs exact oven temperature.");
        Recipe othersRecipe = createRecipeEntity(other, "Secret Other Dish", RecipeStatus.REJECTED, "Hidden reason");

        Rating r1 = new Rating();
        r1.setRecipe(approved);
        r1.setUser(rater);
        r1.setStars(4);
        ratingRepository.save(r1);

        Rating r2 = new Rating();
        r2.setRecipe(approved);
        r2.setUser(other);
        r2.setStars(5);
        ratingRepository.save(r2);

        Comment c1 = new Comment();
        c1.setRecipe(approved);
        c1.setUser(rater);
        c1.setBody("Loved the spices.");
        commentRepository.save(c1);

        Comment otherComment = new Comment();
        otherComment.setRecipe(othersRecipe);
        otherComment.setUser(owner);
        otherComment.setBody("Should not appear on Meera dashboard");
        commentRepository.save(otherComment);

        mockMvc.perform(get("/my").with(user(new AppUserPrincipal(owner))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("4.5 / 5")))
                .andExpect(content().string(containsString("Needs exact oven temperature.")))
                .andExpect(content().string(containsString("Loved the spices.")))
                .andExpect(content().string(not(containsString("Secret Other Dish"))))
                .andExpect(content().string(not(containsString("Hidden reason"))));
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

    private Recipe createRecipeEntity(User author, String title, RecipeStatus status, String rejectionReason) {
        Recipe recipe = new Recipe();
        recipe.setAuthor(author);
        recipe.setTitle(title);
        recipe.setSummary("Simple homemade recipe with clear steps.");
        recipe.setCategory(RecipeCategory.MAIN_COURSE);
        recipe.setDifficulty(RecipeDifficulty.EASY);
        recipe.setPrepMinutes(10);
        recipe.setCookMinutes(20);
        recipe.setServings(4);
        recipe.setIngredientsText("1 cup rice\n2 cups water");
        recipe.setInstructionsText("Wash rice.\nCook until tender.");
        recipe.setStatus(status);
        recipe.setRejectionReason(rejectionReason);
        return recipeRepository.save(recipe);
    }
}
