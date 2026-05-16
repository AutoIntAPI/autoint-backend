package io.autoint.repository;

import io.autoint.model.entity.GitHubInstallationToken;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GitHubInstallationTokenRepository extends JpaRepository<GitHubInstallationToken, UUID> {
    Optional<GitHubInstallationToken> findByInstallationId(Long installationId);
}
