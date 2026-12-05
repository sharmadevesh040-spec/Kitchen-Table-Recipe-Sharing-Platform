package com.kitchentable;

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
import com.kitchentable.user.AdminUserSummary;
import com.kitchentable.user.Role;
import com.kitchentable.user.User;
import com.kitchentable.user.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
class RepositoryMappingTests {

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
    private EntityManager entityManager;

    @Test
    void userEmailIsNormalizedToLowercase() {
        User user = createUser("Ananya Rao", "Ananya.Rao@Example.COM", Role.USER);
        assertThat(user.getEmail()).isEqualTo("ananya.rao@example.com");
        assertThat(userRepository.findByEmailIgnoreCase("ANANYA.RAO@example.com")).isPresent();
    }

    @Test
    void recipeFormulaFieldsAndSortingWorkWithSpecifications() {
        User author = createUser("Chef One", "chef1@example.com", Role.USER);
        User raterOne = createUser("Rater One", "rater1@example.com", Role.USER);
        User raterTwo = createUser("Rater Two", "rater2@example.com", Role.USER);

        Recipe dal = createRecipe(author, "Dal tadka", RecipeStatus.APPROVED);
        Recipe poha = createRecipe(author, "Poha", RecipeStatus.APPROVED);

        addRating(raterOne, dal, 4);
        addRating(raterTwo, dal, 5);
        addRating(raterOne, poha, 3);

        addComment(raterOne, poha, "Light breakfast");
        addComment(raterTwo, poha, "Quick to make");

        entityManager.flush();
        entityManager.clear();

        Specification<Recipe> approvedSpec = (root, query, cb) -> cb.equal(root.get("status"), RecipeStatus.APPROVED);

        Page<Recipe> topRated = recipeRepository.findAll(
                approvedSpec,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "averageRating", "ratingCount"))
        );
        assertThat(topRated.getContent()).extracting(Recipe::getTitle)
                .containsExactly("Dal tadka", "Poha");
        assertThat(topRated.getContent().get(0).getAverageRating()).isEqualTo(4.5);
        assertThat(topRated.getContent().get(0).getRatingCount()).isEqualTo(2);

        Page<Recipe> mostDiscussed = recipeRepository.findAll(
                approvedSpec,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "commentCount"))
        );
        assertThat(mostDiscussed.getContent()).extracting(Recipe::getTitle)
                .containsExactly("Poha", "Dal tadka");
        assertThat(mostDiscussed.getContent().get(0).getCommentCount()).isEqualTo(2);
    }

    @Test
    void ratingUniqueConstraintPreventsDuplicateRatingPerUserAndRecipe() {
        User author = createUser("Author", "author@example.com", Role.USER);
        User rater = createUser("Rater", "rater@example.com", Role.USER);
        Recipe recipe = createRecipe(author, "Masala chai", RecipeStatus.APPROVED);

        addRating(rater, recipe, 5);
        entityManager.flush();

        assertThatThrownBy(() -> {
            addRating(rater, recipe, 4);
            entityManager.flush();
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void adminUserSummariesReturnRecipeCountsAndActivitySurvivesDeletion() {
        User author = createUser("Meera Nair", "meera@example.com", Role.USER);
        Recipe recipe = createRecipe(author, "Shakshuka", RecipeStatus.APPROVED);

        ActivityLog log = new ActivityLog();
        log.setType(ActivityType.RECIPE_SUBMITTED);
        log.setActorId(author.getId());
        log.setActorName(author.getName());
        log.setRecipeId(recipe.getId());
        log.setRecipeTitle(recipe.getTitle());
        activityLogRepository.save(log);

        entityManager.flush();
        entityManager.clear();

        Page<AdminUserSummary> page = userRepository.searchSummaries("%meera%", PageRequest.of(0, 10));
        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().get(0).recipeCount()).isEqualTo(1);

        recipeRepository.deleteById(recipe.getId());
        userRepository.deleteById(author.getId());
        entityManager.flush();
        entityManager.clear();

        List<ActivityLog> logs = activityLogRepository.findTop100ByOrderByCreatedAtDescIdDesc();
        assertThat(logs).hasSize(1);
        assertThat(logs.get(0).getActorName()).isEqualTo("Meera Nair");
        assertThat(logs.get(0).getRecipeTitle()).isEqualTo("Shakshuka");
    }

    private User createUser(String name, String email, Role role) {
        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPasswordHash("$2a$10$dummyhashvalue12345678901234567890123456789012");
        user.setRole(role);
        user.setEnabled(true);
        return userRepository.save(user);
    }

    private Recipe createRecipe(User author, String title, RecipeStatus status) {
        Recipe recipe = new Recipe();
        recipe.setTitle(title);
        recipe.setSummary("Simple homemade recipe for daily cooking.");
        recipe.setCategory(RecipeCategory.MAIN_COURSE);
        recipe.setDifficulty(RecipeDifficulty.EASY);
        recipe.setPrepMinutes(10);
        recipe.setCookMinutes(20);
        recipe.setServings(2);
        recipe.setIngredientsText("1 cup lentils\n2 cups water");
        recipe.setInstructionsText("Rinse lentils well.\nSimmer until tender.");
        recipe.setStatus(status);
        recipe.setAuthor(author);
        return recipeRepository.save(recipe);
    }

    private void addRating(User user, Recipe recipe, int stars) {
        Rating rating = new Rating();
        rating.setUser(user);
        rating.setRecipe(recipe);
        rating.setStars(stars);
        ratingRepository.save(rating);
    }

    private void addComment(User user, Recipe recipe, String body) {
        Comment comment = new Comment();
        comment.setUser(user);
        comment.setRecipe(recipe);
        comment.setBody(body);
        commentRepository.save(comment);
    }
}
