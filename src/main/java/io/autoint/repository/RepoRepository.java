package io.autoint.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.autoint.enums.RepoProvider;
import io.autoint.enums.RepoStatus;
import io.autoint.model.entity.Repo;

public interface RepoRepository extends JpaRepository<Repo, UUID> {

    Optional<Repo> findByProviderAndFullName(RepoProvider provider, String fullName);

    boolean existsByIdAndProjectId(UUID repoId, UUID projectId);

    List<Repo> findByProjectId(UUID projectId);

    List<Repo> findByProjectIdAndStatus(UUID projectId, RepoStatus status);

    List<Repo> findByProjectIdAndProvider(UUID projectId, RepoProvider provider);

    boolean existsByProjectIdAndFullName(UUID projectId, String fullName);

    Optional<Repo> findByProjectIdAndFullName(UUID projectId, String fullName);

    @Query("SELECT r.project.id FROM Repo r WHERE r.id = :repoId")
    Optional<UUID> findProjectIdById(@Param("repoId") UUID repoId);

    boolean existsByProjectIdAndName(UUID projectId, String name);

    Optional<Repo> findByProjectIdAndName(UUID projectId, String name);
}