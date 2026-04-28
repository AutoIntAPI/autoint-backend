package io.autoint.repository;

import io.autoint.model.entity.Repo;
import io.autoint.enums.RepoProvider;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RepoRepository extends JpaRepository<Repo, UUID> {

    Optional<Repo> findByProviderAndFullName(RepoProvider provider, String fullName);

    boolean existsByIdAndOrganizationId(UUID repoId, UUID organizationId);
}