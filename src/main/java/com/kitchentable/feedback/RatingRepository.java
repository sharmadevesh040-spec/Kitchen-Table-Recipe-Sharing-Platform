package com.kitchentable.feedback;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RatingRepository extends JpaRepository<Rating, Long> {

    Optional<Rating> findByUserIdAndRecipeId(Long userId, Long recipeId);

    long countByRecipeAuthorId(Long authorId);

    @EntityGraph(attributePaths = {"user", "recipe"})
    List<Rating> findByRecipeAuthorIdOrderByUpdatedAtDesc(Long authorId, Pageable pageable);

    void deleteByRecipeId(Long recipeId);

    void deleteByUserId(Long userId);

    void deleteByRecipeAuthorId(Long authorId);
}
