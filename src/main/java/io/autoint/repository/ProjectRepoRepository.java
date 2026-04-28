package io.autoint.repository;

import io.autoint.model.entity.ProjectRepo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectRepoRepository extends JpaRepository<ProjectRepo, UUID> {

    List<ProjectRepo> findByProjectId(UUID projectId);

    Page<ProjectRepo> findByProjectId(UUID projectId, Pageable pageable);

    List<ProjectRepo> findByRepoId(UUID repoId);

    boolean existsByProjectIdAndRepoId(UUID projectId, UUID repoId);

    Optional<ProjectRepo> findByProjectIdAndRepoId(UUID projectId, UUID repoId);

    @Query("SELECT COUNT(DISTINCT pr.repo.id) FROM ProjectRepo pr WHERE pr.project.organization.id = :organizationId")
    long countDistinctRepoByOrganizationId(@Param("organizationId") UUID organizationId);
}
