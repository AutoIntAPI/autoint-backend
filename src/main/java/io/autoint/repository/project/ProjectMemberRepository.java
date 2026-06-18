package io.autoint.repository.project;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.autoint.entity.Project;
import io.autoint.entity.ProjectMember;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, UUID> {

    Optional<ProjectMember> findByProject_IdAndUser_Id(UUID projectId, UUID userId);

    List<ProjectMember> findByUser_Id(UUID userId);

    boolean existsByProject_IdAndUser_Id(UUID projectId, UUID userId);

    List<ProjectMember> findByProject_Id(UUID projectId);

    Page<ProjectMember> findByProject_Id(UUID projectId, Pageable pageable);

    /**
     * Returns all project IDs within the given organization that the user belongs
     * to.
     */
    @Query("SELECT m.project FROM ProjectMember m WHERE m.project.organization.id = :orgId AND m.user.id = :userId")
    List<Project> findProjectsByOrgIdAndUserId(@Param("orgId") UUID orgId, @Param("userId") UUID userId);

    /**
     * Returns all organization IDs for organizations where the user is a project
     * member.
     */
    @Query("SELECT DISTINCT m.project.organization.id FROM ProjectMember m WHERE m.user.id = :userId")
    List<UUID> findOrganizationIdsByUserId(@Param("userId") UUID userId);

    /**
     * Returns the count of distinct users who are project members in any project
     * belonging to the org.
     */
    @Query("SELECT COUNT(DISTINCT m.user.id) FROM ProjectMember m WHERE m.project.organization.id = :orgId")
    long countDistinctMembersByOrgId(@Param("orgId") UUID orgId);
}