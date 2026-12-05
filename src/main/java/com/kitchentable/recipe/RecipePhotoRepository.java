package com.kitchentable.recipe;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface RecipePhotoRepository extends JpaRepository<RecipePhoto, Long> {

    List<RecipePhoto> findByRecipeIdOrderByPositionAscIdAsc(Long recipeId);

    List<RecipePhoto> findByRecipeIdInOrderByRecipeIdAscPositionAscIdAsc(Collection<Long> recipeIds);

    List<RecipePhoto> findByRecipeAuthorId(Long authorId);

    void deleteByRecipeId(Long recipeId);
}
