package com.kitchentable;

import com.kitchentable.activity.ActivityLogRepository;
import com.kitchentable.config.Messages;
import com.kitchentable.feedback.CommentRepository;
import com.kitchentable.feedback.RatingRepository;
import com.kitchentable.recipe.PhotoStorageService;
import com.kitchentable.recipe.Recipe;
import com.kitchentable.recipe.RecipeCategory;
import com.kitchentable.recipe.RecipeDifficulty;
import com.kitchentable.recipe.RecipeDiscoveryService;
import com.kitchentable.recipe.RecipeDiscoveryViewModels.RecipeSearchFilter;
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
import com.kitchentable.web.GlobalExceptionHandler;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RemainingEdgeCasesAndSqlTests {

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
    private PhotoStorageService photoStorageService;

    @Autowired
    private RecipeDiscoveryService discoveryService;

    @Autowired
    private GlobalExceptionHandler exceptionHandler;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private static final byte[] VALID_WEBP = new byte[]{
            'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '
    };

    private static final byte[] VALID_PNG = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D
    };

    @BeforeEach
    @AfterEach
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
    void discoveryQueryCountDoesNotGrowWithPageSize() {
        User admin = createUser("Admin", "admin@example.com", Role.ADMIN);
        User cook = createUser("Cook", "cook@example.com", Role.USER);
        for (int i = 0; i < 24; i++) {
            Recipe recipe = createRecipe(cook, "Dish " + i, RecipeStatus.APPROVED);
            RecipePhoto photo = new RecipePhoto();
            photo.setRecipe(recipe);
            photo.setStoredFileName("file-" + i + ".png");
            photo.setOriginalName("photo.png");
            photo.setContentType("image/png");
            photo.setSizeBytes(100);
            photo.setPosition(0);
            photoRepository.save(photo);
        }

        SessionFactory sf = entityManagerFactory.unwrap(SessionFactory.class);
        Statistics stats = sf.getStatistics();
        stats.setStatisticsEnabled(true);
        try {
            settingsService.update(new SettingsForm("Kitchen Table", true, false, true, true, 6, 5), admin);
            stats.clear();
            discoveryService.discover(new RecipeSearchFilter(null, null, null, null, "newest"), 0);
            long queriesForSix = stats.getPrepareStatementCount();

            settingsService.update(new SettingsForm("Kitchen Table", true, false, true, true, 24, 5), admin);
            stats.clear();
            discoveryService.discover(new RecipeSearchFilter(null, null, null, null, "newest"), 0);
            long queriesForTwentyFour = stats.getPrepareStatementCount();

            assertThat(queriesForSix).isLessThanOrEqualTo(4);
            assertThat(queriesForTwentyFour).isEqualTo(queriesForSix);
        } finally {
            stats.setStatisticsEnabled(false);
        }
    }

    @Test
    void editRemovesCheckedPhotoFileAfterCommitAndWebpUploadsWork() throws Exception {
        User cook = createUser("Cook", "cook@example.com", Role.USER);

        MockMultipartFile png = new MockMultipartFile("photos", "one.png", "image/png", VALID_PNG);
        MockMultipartFile webp = new MockMultipartFile("photos", "two.webp", "image/webp", VALID_WEBP);

        mockMvc.perform(multipart("/recipes/new")
                        .file(png)
                        .file(webp)
                        .with(csrf())
                        .with(user(new AppUserPrincipal(cook)))
                        .param("title", "Two Photo Toast")
                        .param("summary", "Crisp toast with two test images.")
                        .param("category", "BREAKFAST")
                        .param("difficulty", "EASY")
                        .param("prepMinutes", "3")
                        .param("cookMinutes", "4")
                        .param("servings", "1")
                        .param("ingredients", "2 slices bread\n1 tbsp butter")
                        .param("instructions", "Butter the bread.\nToast until golden."))
                .andExpect(status().is3xxRedirection());

        Recipe recipe = recipeRepository.findByAuthorId(cook.getId()).get(0);
        List<RecipePhoto> photos = photoRepository.findByRecipeIdOrderByPositionAscIdAsc(recipe.getId());
        assertThat(photos).hasSize(2);
        assertThat(photos.get(1).getContentType()).isEqualTo("image/webp");

        mockMvc.perform(get("/uploads/" + photos.get(1).getStoredFileName()))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        Path removedPath = tempUploadDir.resolve(photos.get(0).getStoredFileName()).normalize();
        Path keptPath = tempUploadDir.resolve(photos.get(1).getStoredFileName()).normalize();

        mockMvc.perform(multipart("/recipes/" + recipe.getId() + "/edit")
                        .with(csrf())
                        .with(user(new AppUserPrincipal(cook)))
                        .param("title", "One Photo Toast")
                        .param("summary", "Crisp toast with one photo kept.")
                        .param("category", "BREAKFAST")
                        .param("difficulty", "EASY")
                        .param("prepMinutes", "3")
                        .param("cookMinutes", "4")
                        .param("servings", "1")
                        .param("ingredients", "2 slices bread\n1 tbsp butter")
                        .param("instructions", "Butter the bread.\nToast until golden.")
                        .param("removePhotoIds", photos.get(0).getId().toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/my/recipes"));

        assertThat(Files.exists(removedPath)).isFalse();
        assertThat(Files.exists(keptPath)).isTrue();
        List<RecipePhoto> remaining = photoRepository.findByRecipeIdOrderByPositionAscIdAsc(recipe.getId());
        assertThat(remaining).hasSize(1);
        assertThat(remaining.get(0).getPosition()).isZero();
    }

    @Test
    void pathTraversalGuardRejectsEscapingUploadDirectory() {
        assertThatThrownBy(() -> photoStorageService.resolveSafely("../../x.png"))
                .isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> photoStorageService.resolveSafely("..\\x.png"))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void maxUploadSizeHandlerRedirectsToFormWithError() {
        MockHttpServletRequest newReq = new MockHttpServletRequest("POST", "/recipes/new");
        RedirectAttributesModelMap ra = new RedirectAttributesModelMap();
        String newView = exceptionHandler.handleMaxUploadSize(newReq, new MockHttpServletResponse(), ra);
        assertThat(newView).isEqualTo("redirect:/recipes/new");
        assertThat(ra.getFlashAttributes().get("errorMessage")).isEqualTo(Messages.PHOTO_TOO_LARGE);

        MockHttpServletRequest editReq = new MockHttpServletRequest("POST", "/recipes/42/edit");
        RedirectAttributesModelMap ra2 = new RedirectAttributesModelMap();
        String editView = exceptionHandler.handleMaxUploadSize(editReq, new MockHttpServletResponse(), ra2);
        assertThat(editView).isEqualTo("redirect:/recipes/42/edit");
    }

    @Test
    void errorPagesHaveNoStackTraceAndMyLinkAppearsOnlyForRegularUser() throws Exception {
        User cook = createUser("Cook", "cook@example.com", Role.USER);
        User admin = createUser("Admin", "admin@example.com", Role.ADMIN);

        mockMvc.perform(get("/recipes/999999"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("404 Not Found")))
                .andExpect(content().string(not(containsString("Exception"))));

        mockMvc.perform(get("/recipes"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("My dashboard"))));

        mockMvc.perform(get("/recipes").with(user(new AppUserPrincipal(admin))))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("My dashboard"))));

        mockMvc.perform(get("/recipes").with(user(new AppUserPrincipal(cook))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("My dashboard")));

        mockMvc.perform(get("/my/recipes"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));

        mockMvc.perform(get("/my/recipes").with(user(new AppUserPrincipal(admin))))
                .andExpect(status().isForbidden());
    }

    @Test
    void emptyDiscoveryShowsWordingAndClearFiltersLink() throws Exception {
        mockMvc.perform(get("/recipes").param("q", "nonexistentdishxyz"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No recipes match your current search or filters.")))
                .andExpect(content().string(containsString("Clear filters")));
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
        recipe.setInstructionsText("Rinse lentils.\nSimmer until done.");
        recipe.setStatus(status);
        return recipeRepository.save(recipe);
    }
}
