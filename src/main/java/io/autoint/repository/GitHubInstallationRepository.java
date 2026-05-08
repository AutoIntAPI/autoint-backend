package io.autoint.repository;

import io.autoint.model.entity.GitHubInstallation;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GitHubInstallationRepository extends JpaRepository<GitHubInstallation, UUID> {

    Optional<GitHubInstallation> findByInstallationIdAndProjectId(Long installationId, UUID projectId);

    List<GitHubInstallation> findByProjectId(UUID projectId);

    boolean existsByInstallationIdAndProjectId(Long installationId, UUID projectId);
}
