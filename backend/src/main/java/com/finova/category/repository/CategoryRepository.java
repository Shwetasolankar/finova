package com.finova.category.repository;

import com.finova.category.entity.Category;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    /** Default categories plus the user's own. */
    @Query("select c from Category c where (c.userId is null or c.userId = :userId) and c.archived = false "
            + "order by c.kind, c.name")
    List<Category> findVisible(@Param("userId") Long userId);

    @Query("select c from Category c where c.id = :id and (c.userId is null or c.userId = :userId) and c.archived = false")
    Optional<Category> findVisibleById(@Param("id") Long id, @Param("userId") Long userId);

    /** For showing names in lists (includes archived ones used by old transactions). */
    @Query("select c from Category c where c.id in :ids and (c.userId is null or c.userId = :userId)")
    List<Category> findAllVisibleByIds(@Param("ids") Collection<Long> ids, @Param("userId") Long userId);
}
