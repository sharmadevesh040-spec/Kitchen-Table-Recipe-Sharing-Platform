package com.kitchentable.settings;

import com.kitchentable.activity.ActivityService;
import com.kitchentable.activity.ActivityType;
import com.kitchentable.user.User;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class SettingsService {

    private final SystemSettingRepository repository;
    private final ActivityService activityService;

    private volatile SiteSettings cached = SiteSettings.defaults();

    public SettingsService(SystemSettingRepository repository, ActivityService activityService) {
        this.repository = repository;
        this.activityService = activityService;
    }

    @PostConstruct
    @Transactional(readOnly = true)
    public void refreshCache() {
        Map<String, String> stored = repository.findAll().stream()
                .collect(Collectors.toMap(SystemSetting::getKey, SystemSetting::getValue));
        SiteSettings defaults = SiteSettings.defaults();
        this.cached = new SiteSettings(
                stored.getOrDefault(SiteSettings.KEY_SITE_NAME, defaults.siteName()),
                parseBoolean(stored, SiteSettings.KEY_REGISTRATION_OPEN, defaults.registrationOpen()),
                parseBoolean(stored, SiteSettings.KEY_RECIPES_AUTO_APPROVE, defaults.recipesAutoApprove()),
                parseBoolean(stored, SiteSettings.KEY_RATINGS_ENABLED, defaults.ratingsEnabled()),
                parseBoolean(stored, SiteSettings.KEY_COMMENTS_ENABLED, defaults.commentsEnabled()),
                parseInt(stored, SiteSettings.KEY_RECIPES_PAGE_SIZE, defaults.recipesPageSize(), 6, 48),
                parseInt(stored, SiteSettings.KEY_RECIPES_MAX_PHOTOS, defaults.recipesMaxPhotos(), 1, 8)
        );
    }

    public SiteSettings current() {
        return cached;
    }

    @Transactional
    public void update(SettingsForm form, User actor) {
        String cleanName = form.siteName().trim();
        boolean regOpen = form.isRegistrationOpenFlag();
        boolean autoApprove = form.isRecipesAutoApproveFlag();
        boolean ratingsOn = form.isRatingsEnabledFlag();
        boolean commentsOn = form.isCommentsEnabledFlag();
        List<SystemSetting> entries = List.of(
                new SystemSetting(SiteSettings.KEY_SITE_NAME, cleanName),
                new SystemSetting(SiteSettings.KEY_REGISTRATION_OPEN, Boolean.toString(regOpen)),
                new SystemSetting(SiteSettings.KEY_RECIPES_AUTO_APPROVE, Boolean.toString(autoApprove)),
                new SystemSetting(SiteSettings.KEY_RATINGS_ENABLED, Boolean.toString(ratingsOn)),
                new SystemSetting(SiteSettings.KEY_COMMENTS_ENABLED, Boolean.toString(commentsOn)),
                new SystemSetting(SiteSettings.KEY_RECIPES_PAGE_SIZE, Integer.toString(form.recipesPageSize())),
                new SystemSetting(SiteSettings.KEY_RECIPES_MAX_PHOTOS, Integer.toString(form.recipesMaxPhotos()))
        );
        repository.saveAll(entries);
        cached = new SiteSettings(
                cleanName,
                regOpen,
                autoApprove,
                ratingsOn,
                commentsOn,
                form.recipesPageSize(),
                form.recipesMaxPhotos()
        );
        activityService.record(
                ActivityType.SETTINGS_UPDATED,
                actor,
                null,
                "Updated site settings for " + cleanName
        );
    }

    private static boolean parseBoolean(Map<String, String> stored, String key, boolean fallback) {
        String value = stored.get(key);
        return value == null ? fallback : Boolean.parseBoolean(value);
    }

    private static int parseInt(Map<String, String> stored, String key, int fallback, int min, int max) {
        String value = stored.get(key);
        if (value == null) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            return Math.max(min, Math.min(max, parsed));
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
