package io.autoint.repository.repo;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import io.autoint.entity.GitHubInstallationToken;

public interface GitHubInstallationTokenRepository extends JpaRepository<GitHubInstallationToken, UUID> {
    Optional<GitHubInstallationToken> findByInstallationId(Long installationId);
}
