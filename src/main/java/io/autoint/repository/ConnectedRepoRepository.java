package io.autoint.repository;

import io.autoint.enums.RepoProvider;
import io.autoint.enums.RepoStatus;
import io.autoint.model.entity.ConnectedRepo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConnectedRepoRepository extends JpaRepository<ConnectedRepo, UUID> {

    List<ConnectedRepo> findByOrganizationId(UUID orgId);

    List<ConnectedRepo> findByOrganizationIdAndStatus(UUID orgId, RepoStatus status);

    List<ConnectedRepo> findByOrganizationIdAndProvider(UUID orgId, RepoProvider provider);

    boolean existsByOrganizationIdAndFullName(UUID orgId, String fullName);

    Optional<ConnectedRepo> findByOrganizationIdAndFullName(UUID orgId, String fullName);
}
