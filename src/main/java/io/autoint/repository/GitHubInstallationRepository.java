package io.autoint.repository;

import io.autoint.model.entity.GitHubInstallation;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GitHubInstallationRepository extends JpaRepository<GitHubInstallation, UUID> {

    Optional<GitHubInstallation> findByInstallationId(Long installationId);

    boolean existsByInstallationId(Long installationId);
}
