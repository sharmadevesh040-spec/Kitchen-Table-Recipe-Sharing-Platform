package com.kitchentable.recipe;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class RecipeSpecifications {

    private RecipeSpecifications() {
    }

    public static String escapeLikePattern(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String escaped = raw.trim().toLowerCase(Locale.ROOT)
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return "%" + escaped + "%";
    }

    public static Specification<Recipe> approvedWithFilter(
            String q,
            RecipeCategory category,
            RecipeDifficulty difficulty,
            Integer maxMinutes
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("status"), RecipeStatus.APPROVED));

            String pattern = escapeLikePattern(q);
            if (pattern != null) {
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern, '!'),
                        cb.like(cb.lower(root.get("summary")), pattern, '!'),
                        cb.like(cb.lower(root.get("ingredientsText")), pattern, '!'),
                        cb.like(cb.lower(root.get("author").get("name")), pattern, '!')
                ));
            }
            if (category != null) {
                predicates.add(cb.equal(root.get("category"), category));
            }
            if (difficulty != null) {
                predicates.add(cb.equal(root.get("difficulty"), difficulty));
            }
            if (maxMinutes != null && maxMinutes > 0) {
                predicates.add(cb.le(
                        cb.sum(root.get("prepMinutes"), root.get("cookMinutes")),
                        maxMinutes
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
