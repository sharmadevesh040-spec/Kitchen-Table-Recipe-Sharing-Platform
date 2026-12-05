package com.kitchentable;

import com.kitchentable.activity.ActivityBroadcaster;
import com.kitchentable.activity.ActivityLogRepository;
import com.kitchentable.activity.ActivityRecordedEvent;
import com.kitchentable.activity.ActivityService;
import com.kitchentable.activity.ActivityType;
import com.kitchentable.feedback.CommentRepository;
import com.kitchentable.feedback.RatingRepository;
import com.kitchentable.recipe.RecipePhotoRepository;
import com.kitchentable.recipe.RecipeRepository;
import com.kitchentable.settings.SettingsForm;
import com.kitchentable.settings.SettingsService;
import com.kitchentable.settings.SiteSettings;
import com.kitchentable.settings.SystemSettingRepository;
import com.kitchentable.user.Role;
import com.kitchentable.user.User;
import com.kitchentable.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@AutoConfigureMockMvc
class SettingsAndActivityTests {

    @Autowired
    private SettingsService settingsService;

    @Autowired
    private SystemSettingRepository settingRepository;

    @Autowired
    private ActivityService activityService;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private ActivityBroadcaster activityBroadcaster;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private RatingRepository ratingRepository;

    @Autowired
    private RecipePhotoRepository photoRepository;

    @Autowired
    private RecipeRepository recipeRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void resetState() {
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
    void settingsDefaultsLoadAndCacheUpdatesOnSave() {
        SiteSettings defaults = settingsService.current();
        assertThat(defaults.siteName()).isEqualTo("Kitchen Table");
        assertThat(defaults.registrationOpen()).isTrue();
        assertThat(defaults.recipesAutoApprove()).isFalse();
        assertThat(defaults.ratingsEnabled()).isTrue();
        assertThat(defaults.commentsEnabled()).isTrue();
        assertThat(defaults.recipesPageSize()).isEqualTo(12);
        assertThat(defaults.recipesMaxPhotos()).isEqualTo(5);

        User admin = createAdmin();
        settingsService.update(
                new SettingsForm("Spice Shelf", false, true, false, false, 24, 3),
                admin
        );

        SiteSettings updated = settingsService.current();
        assertThat(updated.siteName()).isEqualTo("Spice Shelf");
        assertThat(updated.registrationOpen()).isFalse();
        assertThat(updated.recipesAutoApprove()).isTrue();
        assertThat(updated.ratingsEnabled()).isFalse();
        assertThat(updated.commentsEnabled()).isFalse();
        assertThat(updated.recipesPageSize()).isEqualTo(24);
        assertThat(updated.recipesMaxPhotos()).isEqualTo(3);

        settingsService.refreshCache();
        assertThat(settingsService.current()).isEqualTo(updated);
        assertThat(activityLogRepository.findTop100ByOrderByCreatedAtDescIdDesc())
                .extracting(log -> log.getType())
                .containsExactly(ActivityType.SETTINGS_UPDATED);
    }

    @Test
    void committedActivityWritesAndBroadcastsWhileRolledBackActionWritesNothingAndStreamsNothing() {
        RecordingEmitter goodEmitter = new RecordingEmitter(false);
        RecordingEmitter brokenEmitter = new RecordingEmitter(true);
        activityBroadcaster.onActivityRecorded(new ActivityRecordedEvent(null)); // no-op when no emitters

        SseEmitter subscribedGood = subscribeCustom(goodEmitter);
        SseEmitter subscribedBroken = subscribeCustom(brokenEmitter);
        int before = activityBroadcaster.subscriberCount();
        assertThat(before).isGreaterThanOrEqualTo(2);

        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        assertThatThrownBy(() -> txTemplate.executeWithoutResult(status -> {
            activityService.record(ActivityType.RECIPE_DELETED, null, "Tester", 99L, "Ghost", "Should roll back");
            throw new IllegalStateException("Forced rollback");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(activityLogRepository.findTop100ByOrderByCreatedAtDescIdDesc()).isEmpty();
        assertThat(goodEmitter.sentCount).isZero();

        User admin = createAdmin();
        activityService.record(ActivityType.ADMIN_USER_CREATED, admin, null, "Created cook account");

        assertThat(activityLogRepository.findTop100ByOrderByCreatedAtDescIdDesc()).hasSize(1);
        assertThat(goodEmitter.sentCount).isEqualTo(1);
        assertThat(goodEmitter.payloads.get(0)).contains("ADMIN_USER_CREATED");
        assertThat(activityBroadcaster.subscriberCount()).isLessThan(before);

        subscribedGood.complete();
        subscribedBroken.complete();
    }

    private SseEmitter subscribeCustom(RecordingEmitter emitter) {
        try {
            var method = ActivityBroadcaster.class.getDeclaredMethod("register", SseEmitter.class);
            method.setAccessible(true);
            method.invoke(activityBroadcaster, emitter);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return emitter;
    }

    private User createAdmin() {
        User user = new User();
        user.setName("Admin");
        user.setEmail("admin@kitchentable.test");
        user.setPasswordHash(passwordEncoder.encode("Admin@12345"));
        user.setRole(Role.ADMIN);
        user.setEnabled(true);
        return userRepository.save(user);
    }

    static class RecordingEmitter extends SseEmitter {
        private final boolean failOnSend;
        final List<String> payloads = new ArrayList<>();
        int sentCount = 0;

        RecordingEmitter(boolean failOnSend) {
            super(60_000L);
            this.failOnSend = failOnSend;
        }

        @Override
        public void send(SseEventBuilder builder) throws IOException {
            if (failOnSend) {
                throw new IOException("Broken pipe");
            }
            sentCount++;
            payloads.add(builder.build().stream()
                    .map(d -> String.valueOf(d.getData()))
                    .collect(Collectors.joining()));
        }
    }
}
