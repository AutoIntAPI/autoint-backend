package io.autoint.repository;

import io.autoint.enums.RepoProvider;
import io.autoint.enums.RepoStatus;
import io.autoint.model.entity.Repo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RepoRepository extends JpaRepository<Repo, UUID> {

    Optional<Repo> findByProviderAndFullName(RepoProvider provider, String fullName);

    boolean existsByIdAndOrganizationId(UUID repoId, UUID organizationId);

    List<Repo> findByOrganizationId(UUID orgId);

    List<Repo> findByOrganizationIdAndStatus(UUID orgId, RepoStatus status);

    List<Repo> findByOrganizationIdAndProvider(UUID orgId, RepoProvider provider);

    boolean existsByOrganizationIdAndFullName(UUID orgId, String fullName);

    Optional<Repo> findByOrganizationIdAndFullName(UUID orgId, String fullName);

    @Query("SELECT r.organizationId FROM Repo r WHERE r.id = :repoId")
    Optional<UUID> findOrganizationIdById(@Param("repoId") UUID repoId);
}
