package com.kitchentable.recipe;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface RecipeRepository extends JpaRepository<Recipe, Long>, JpaSpecificationExecutor<Recipe> {

    @Override
    @EntityGraph(attributePaths = {"author"})
    Page<Recipe> findAll(Specification<Recipe> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"author", "reviewedBy"})
    Optional<Recipe> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"author"})
    Page<Recipe> findByAuthorIdOrderByCreatedAtDescIdDesc(Long authorId, Pageable pageable);

    @EntityGraph(attributePaths = {"author"})
    List<Recipe> findByAuthorIdAndStatusOrderByUpdatedAtDesc(Long authorId, RecipeStatus status);

    @EntityGraph(attributePaths = {"author"})
    List<Recipe> findTop5ByStatusOrderByCreatedAtAscIdAsc(RecipeStatus status);

    @Query("""
            select r from Recipe r
            join fetch r.author a
            where (:status is null or r.status = :status)
              and (:pattern is null
                   or lower(r.title) like :pattern escape '!'
                   or lower(a.name) like :pattern escape '!')
            order by r.createdAt desc, r.id desc
            """)
    Page<Recipe> searchForAdmin(
            @Param("status") RecipeStatus status,
            @Param("pattern") String pattern,
            Pageable pageable
    );

    List<Recipe> findByAuthorId(Long authorId);

    long countByStatus(RecipeStatus status);

    long countByAuthorId(Long authorId);

    long countByAuthorIdAndStatus(Long authorId, RecipeStatus status);

    @Query("""
            select coalesce(avg(rt.stars * 1.0), 0.0)
            from Rating rt
            join rt.recipe r
            where r.author.id = :authorId and r.status = :status
            """)
    Double findAverageRatingForAuthorByStatus(
            @Param("authorId") Long authorId,
            @Param("status") RecipeStatus status
    );

    @Query("""
            select count(rt.id)
            from Rating rt
            join rt.recipe r
            where r.author.id = :authorId and r.status = :status
            """)
    long countRatingsForAuthorByStatus(
            @Param("authorId") Long authorId,
            @Param("status") RecipeStatus status
    );

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Recipe r set r.reviewedBy = null where r.reviewedBy.id = :userId")
    void clearReviewedByUserId(@Param("userId") Long userId);

    @Query("select r.createdAt from Recipe r where r.createdAt >= :since")
    List<Instant> findCreatedAtSince(@Param("since") Instant since);

    @Query("select r.status, count(r.id) from Recipe r group by r.status")
    List<Object[]> countGroupedByStatus();

    @Query("select r.category, r.status, count(r.id) from Recipe r group by r.category, r.status")
    List<Object[]> countGroupedByCategoryAndStatus();

    @EntityGraph(attributePaths = {"author"})
    @Query("""
            select r from Recipe r
            where r.status = com.kitchentable.recipe.RecipeStatus.APPROVED
              and (select count(rt.id) from Rating rt where rt.recipe = r) >= 2
            order by (select coalesce(avg(rt.stars * 1.0), 0.0) from Rating rt where rt.recipe = r) desc,
                     (select count(rt.id) from Rating rt where rt.recipe = r) desc,
                     r.title asc
            """)
    List<Recipe> findTopRatedApproved(Pageable pageable);

    @EntityGraph(attributePaths = {"author"})
    @Query("""
            select r from Recipe r
            where r.status = com.kitchentable.recipe.RecipeStatus.APPROVED
              and (select count(c.id) from Comment c where c.recipe = r) > 0
            order by (select count(c.id) from Comment c where c.recipe = r) desc,
                     r.createdAt desc
            """)
    List<Recipe> findMostCommentedApproved(Pageable pageable);
}
