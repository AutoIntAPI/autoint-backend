package io.autoint.repository;

import io.autoint.enums.ProjectRole;
import io.autoint.model.entity.Project;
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

    /**
     * Returns all project IDs within the given organization that the user belongs to.
     */
    @Query("SELECT m.project FROM ProjectMember m WHERE m.project.organization.id = :orgId AND m.userId = :userId")
    List<Project> findProjectsByOrgIdAndUserId(@Param("orgId") UUID orgId, @Param("userId") UUID userId);

    /**
     * Returns all organization IDs for organizations where the user is a project member.
     */
    @Query("SELECT DISTINCT m.project.organization.id FROM ProjectMember m WHERE m.userId = :userId")
    List<UUID> findOrganizationIdsByUserId(@Param("userId") UUID userId);

    /**
     * Returns the count of distinct users who are project members in any project
     * belonging to the org.
     */
    @Query("SELECT COUNT(DISTINCT m.userId) FROM ProjectMember m WHERE m.project.organization.id = :orgId")
    long countDistinctMembersByOrgId(@Param("orgId") UUID orgId);
}