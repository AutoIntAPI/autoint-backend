package io.autoint.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.autoint.enums.UserStatus;
import io.autoint.model.entity.User;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

  List<User> findByOrganizationIdAndStatusOrderByCreatedAtDesc(UUID organizationId, UserStatus status);

  List<User> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);

    boolean existsByEmail(String email);

    @Query("""
        SELECT u FROM User u
        WHERE u.organizationId = :organizationId
          AND (
            LOWER(u.firstName) LIKE LOWER(CONCAT('%', :keyword, '%'))
            OR LOWER(u.lastName) LIKE LOWER(CONCAT('%', :keyword, '%'))
            OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
          )
        ORDER BY u.createdAt DESC
        """)
    List<User> searchByNameOrEmail(@Param("organizationId") UUID organizationId,
                                   @Param("keyword") String keyword);

    @Query("SELECT u.avatarData FROM User u WHERE u.id = :userId")
    Optional<byte[]> findAvatarDataByUserId(@Param("userId") UUID userId);

    @Query("SELECT u.avatarContentType FROM User u WHERE u.id = :userId")
    Optional<String> findAvatarContentTypeByUserId(@Param("userId") UUID userId);

    Optional<User> findByUsername(String username);

    Boolean existsByUsername(String username);
}
