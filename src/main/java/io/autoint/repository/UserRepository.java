package io.autoint.repository;

import io.autoint.enums.UserStatus;
import io.autoint.model.entity.User;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    Page<User> findByOrganizationIdAndStatus(UUID organizationId, UserStatus status, Pageable pageable);

    Page<User> findByOrganizationId(UUID organizationId, Pageable pageable);

    boolean existsByEmail(String email);

    @Query("""
        SELECT u FROM User u
        WHERE u.organizationId = :organizationId
          AND (
            LOWER(u.firstName) LIKE LOWER(CONCAT('%', :keyword, '%'))
            OR LOWER(u.lastName) LIKE LOWER(CONCAT('%', :keyword, '%'))
            OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
          )
        """)
    Page<User> searchByNameOrEmail(@Param("organizationId") UUID organizationId,
                                   @Param("keyword") String keyword,
                                   Pageable pageable);
}
