package com.kitchentable.feedback;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface CommentRepository extends JpaRepository<Comment, Long> {

    @EntityGraph(attributePaths = {"user"})
    List<Comment> findByRecipeIdOrderByCreatedAtDescIdDesc(Long recipeId);

    long countByCreatedAtAfter(Instant since);

    long countByRecipeAuthorId(Long authorId);

    @EntityGraph(attributePaths = {"user", "recipe"})
    List<Comment> findByRecipeAuthorIdOrderByCreatedAtDesc(Long authorId, Pageable pageable);

    void deleteByRecipeId(Long recipeId);

    void deleteByUserId(Long userId);

    void deleteByRecipeAuthorId(Long authorId);

    @Query("select c.createdAt from Comment c where c.createdAt >= :since")
    List<Instant> findCreatedAtSince(@Param("since") Instant since);
}
