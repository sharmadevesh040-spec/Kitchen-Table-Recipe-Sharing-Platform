package com.kitchentable;

import com.kitchentable.activity.ActivityLogRepository;
import com.kitchentable.config.SeedDataInitializer;
import com.kitchentable.feedback.Comment;
import com.kitchentable.feedback.CommentRepository;
import com.kitchentable.feedback.Rating;
import com.kitchentable.feedback.RatingRepository;
import com.kitchentable.recipe.Recipe;
import com.kitchentable.recipe.RecipeRepository;
import com.kitchentable.recipe.RecipeStatus;
import com.kitchentable.user.Role;
import com.kitchentable.user.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
class SeedDataTests {

    @Autowired
    private SeedDataInitializer seedDataInitializer;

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
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    @AfterEach
    void clean() {
        commentRepository.deleteAll();
        ratingRepository.deleteAll();
        recipeRepository.deleteAll();
        activityLogRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void seedProducesDeterministicCountsAndValidFeedback() {
        seedDataInitializer.seedAll();

        assertThat(userRepository.count()).isEqualTo(6);
        assertThat(userRepository.findByEmailIgnoreCase("admin@kitchentable.test"))
                .get()
                .extracting(u -> u.getRole())
                .isEqualTo(Role.ADMIN);

        assertThat(recipeRepository.count()).isEqualTo(14);
        assertThat(recipeRepository.countByStatus(RecipeStatus.APPROVED)).isEqualTo(10);
        assertThat(recipeRepository.countByStatus(RecipeStatus.PENDING)).isEqualTo(3);
        assertThat(recipeRepository.countByStatus(RecipeStatus.REJECTED)).isEqualTo(1);

        long firstRatingCount = ratingRepository.count();
        long firstCommentCount = commentRepository.count();
        assertThat(firstRatingCount).isGreaterThan(15);
        assertThat(firstCommentCount).isGreaterThan(10);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (Rating r : ratingRepository.findAll()) {
                assertThat(r.getUser().getId()).isNotEqualTo(r.getRecipe().getAuthor().getId());
                assertThat(r.getRecipe().getStatus()).isEqualTo(RecipeStatus.APPROVED);
            }
            for (Comment c : commentRepository.findAll()) {
                assertThat(c.getUser().getId()).isNotEqualTo(c.getRecipe().getAuthor().getId());
                assertThat(c.getRecipe().getStatus()).isEqualTo(RecipeStatus.APPROVED);
            }
        });

        Recipe rejected = recipeRepository.findAll().stream()
                .filter(r -> r.getStatus() == RecipeStatus.REJECTED)
                .findFirst().orElseThrow();
        assertThat(rejected.getRejectionReason()).isNotBlank();

        // Calling run when disabled (or non-empty) does not duplicate rows
        seedDataInitializer.run(new DefaultApplicationArguments());
        assertThat(userRepository.count()).isEqualTo(6);
        assertThat(recipeRepository.count()).isEqualTo(14);
    }
}
