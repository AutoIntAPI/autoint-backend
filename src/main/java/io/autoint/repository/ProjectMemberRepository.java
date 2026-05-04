package io.autoint.repository;

import io.autoint.enums.ProjectRole;
import io.autoint.model.entity.ProjectMember;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, UUID> {

    Optional<ProjectMember> findByProjectIdAndUserId(UUID projectId, UUID userId);

    List<ProjectMember> findByUserId(UUID userId);

    boolean existsByProjectIdAndUserId(UUID projectId, UUID userId);

    List<ProjectMember> findByProjectId(UUID projectId);

    Page<ProjectMember> findByProjectId(UUID projectId, Pageable pageable);

    @Query("SELECT m.projectRole FROM ProjectMember m WHERE m.project.id = :projectId AND m.userId = :userId")
    Optional<ProjectRole> findRoleByProjectIdAndUserId(@Param("projectId") UUID projectId, @Param("userId") UUID userId);

    /**
     * Returns true if the user is a member of any project belonging to the given organization.
     * Used to derive org-level access from project membership.
     */
    @Query("SELECT COUNT(m) > 0 FROM ProjectMember m WHERE m.project.organization.id = :orgId AND m.userId = :userId")
    boolean existsByOrgIdAndUserId(@Param("orgId") UUID orgId, @Param("userId") UUID userId);

    /**
     * Returns all project IDs within the given organization that the user belongs to.
     */
    @Query("SELECT m.project.id FROM ProjectMember m WHERE m.project.organization.id = :orgId AND m.userId = :userId")
    List<UUID> findProjectIdsByOrgIdAndUserId(@Param("orgId") UUID orgId, @Param("userId") UUID userId);

    /**
     * Returns all organization IDs for organizations where the user is a project member.
     */
    @Query("SELECT DISTINCT m.project.organization.id FROM ProjectMember m WHERE m.userId = :userId")
    List<UUID> findOrganizationIdsByUserId(@Param("userId") UUID userId);

    /**
     * Returns all project IDs where the user is a member.
     */
    @Query("SELECT m.project.id FROM ProjectMember m WHERE m.userId = :userId")
    List<UUID> findProjectIdsByUserId(@Param("userId") UUID userId);

    /**
     * Returns the highest-privilege role the user holds across all projects in the given org,
     * represented as a list of distinct roles (caller picks the best one).
     */
    @Query("SELECT DISTINCT m.projectRole FROM ProjectMember m WHERE m.project.organization.id = :orgId AND m.userId = :userId")
    List<ProjectRole> findRolesByOrgIdAndUserId(@Param("orgId") UUID orgId, @Param("userId") UUID userId);

    /**
     * Returns all organization IDs shared between caller and target user (both are project members).
     */
    @Query("SELECT DISTINCT m.project.organization.id FROM ProjectMember m WHERE m.userId = :targetUserId AND m.project.organization.id IN :orgIds")
    List<UUID> findOrganizationIdsSharedWithUser(@Param("targetUserId") UUID targetUserId, @Param("orgIds") List<UUID> orgIds);

    /**
     * Returns the count of distinct users who are project members in any project belonging to the org.
     */
    @Query("SELECT COUNT(DISTINCT m.userId) FROM ProjectMember m WHERE m.project.organization.id = :orgId")
    long countDistinctMembersByOrgId(@Param("orgId") UUID orgId);
}