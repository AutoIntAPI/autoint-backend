package io.autoint.repository.user;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.autoint.entity.User;
import io.autoint.enums.UserStatus;

public interface UserRepository extends JpaRepository<User, UUID> {

        Optional<User> findByEmail(String email);

        boolean existsByEmail(String email);

        Optional<User> findByGoogleId(String googleId);

        Optional<User> findByGithubId(String githubId);

        @Query("SELECT u.avatarData FROM User u WHERE u.id = :userId")
        Optional<byte[]> findAvatarDataByUserId(@Param("userId") UUID userId);

        @Query("SELECT u.avatarContentType FROM User u WHERE u.id = :userId")
        Optional<String> findAvatarContentTypeByUserId(@Param("userId") UUID userId);

        @Query("""
                        SELECT DISTINCT u FROM User u
                        LEFT JOIN FETCH u.organizationMemberships om
                        LEFT JOIN FETCH om.organization
                        WHERE u.id = :id
                        """)
        Optional<User> findByIdWithOrganizations(@Param("id") UUID id);

        @Query("""
                        SELECT DISTINCT u FROM User u
                        LEFT JOIN FETCH u.projectMemberships pm
                        LEFT JOIN FETCH pm.project p
                        LEFT JOIN FETCH p.organization
                        WHERE u.id = :id
                        """)
        Optional<User> findByIdWithProjects(@Param("id") UUID id);

        @Query("""
                        SELECT u FROM User u
                        JOIN u.organizationMemberships om
                        WHERE om.organization.id = :organizationId
                        AND u.status = :status
                        ORDER BY u.createdAt DESC
                        """)
        List<User> findByOrganizationIdAndStatus(
                        @Param("organizationId") UUID organizationId,
                        @Param("status") UserStatus status);

        @Query("""
                        SELECT u FROM User u
                        JOIN u.organizationMemberships om
                        WHERE om.organization.id = :organizationId
                        ORDER BY u.createdAt DESC
                        """)
        List<User> findByOrganizationId(@Param("organizationId") UUID organizationId);

        @Query("""
                        SELECT u FROM User u
                        JOIN u.organizationMemberships om
                        WHERE om.organization.id = :organizationId
                          AND (
                            LOWER(u.displayName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                          )
                        ORDER BY u.createdAt DESC
                        """)
        List<User> searchByOrganizationIdAndNameOrEmail(
                        @Param("organizationId") UUID organizationId,
                        @Param("keyword") String keyword);
}
