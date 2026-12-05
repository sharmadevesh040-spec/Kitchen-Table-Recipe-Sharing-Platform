package com.kitchentable.activity;

import com.kitchentable.recipe.Recipe;
import com.kitchentable.user.User;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

@Service
public class ActivityService {

    private final ActivityLogRepository repository;
    private final ApplicationEventPublisher publisher;
    private final TimeFormatting timeFormatting;
    private final Clock clock;

    public ActivityService(
            ActivityLogRepository repository,
            ApplicationEventPublisher publisher,
            TimeFormatting timeFormatting,
            Clock appClock
    ) {
        this.repository = repository;
        this.publisher = publisher;
        this.timeFormatting = timeFormatting;
        this.clock = appClock;
    }

    @Transactional
    public void record(ActivityType type, User actor, Recipe recipe, String details) {
        Long actorId = actor == null ? null : actor.getId();
        String actorName = actor == null ? "System" : actor.getName();
        Long recipeId = recipe == null ? null : recipe.getId();
        String recipeTitle = recipe == null ? null : recipe.getTitle();
        record(type, actorId, actorName, recipeId, recipeTitle, details);
    }

    @Transactional
    public void record(
            ActivityType type,
            Long actorId,
            String actorName,
            Long recipeId,
            String recipeTitle,
            String details
    ) {
        ActivityLog log = new ActivityLog();
        log.setType(type);
        log.setActorId(actorId);
        log.setActorName(actorName == null || actorName.isBlank() ? "System" : actorName);
        log.setRecipeId(recipeId);
        log.setRecipeTitle(recipeTitle);
        log.setDetails(details);
        log.setCreatedAt(clock.instant());
        ActivityLog saved = repository.save(log);
        publisher.publishEvent(new ActivityRecordedEvent(toItem(saved)));
    }

    @Transactional(readOnly = true)
    public List<ActivityItem> recent() {
        return repository.findTop100ByOrderByCreatedAtDescIdDesc().stream()
                .map(this::toItem)
                .toList();
    }

    private ActivityItem toItem(ActivityLog log) {
        return new ActivityItem(
                log.getId(),
                log.getType().name(),
                log.getType().getLabel(),
                log.getActorName(),
                log.getRecipeId(),
                log.getRecipeTitle(),
                log.getDetails(),
                timeFormatting.dateTime(log.getCreatedAt()),
                log.getCreatedAt()
        );
    }
}
