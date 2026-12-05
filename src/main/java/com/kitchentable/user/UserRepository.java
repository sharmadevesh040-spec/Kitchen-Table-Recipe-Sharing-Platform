package com.kitchentable.user;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    long countByRoleAndEnabledTrue(Role role);

    @Query(
            value = """
                    select new com.kitchentable.user.AdminUserSummary(
                        u.id, u.name, u.email, u.role, u.enabled, u.createdAt, count(r.id)
                    )
                    from User u
                    left join Recipe r on r.author = u
                    where (:pattern is null
                        or lower(u.name) like :pattern escape '!'
                        or lower(u.email) like :pattern escape '!')
                    group by u.id, u.name, u.email, u.role, u.enabled, u.createdAt
                    order by u.createdAt desc, u.id desc
                    """,
            countQuery = """
                    select count(u.id)
                    from User u
                    where (:pattern is null
                        or lower(u.name) like :pattern escape '!'
                        or lower(u.email) like :pattern escape '!')
                    """
    )
    Page<AdminUserSummary> searchSummaries(@Param("pattern") String pattern, Pageable pageable);
}
