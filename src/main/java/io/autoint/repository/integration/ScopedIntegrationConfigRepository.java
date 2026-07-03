package io.autoint.repository.integration;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import io.autoint.entity.ScopedIntegrationConfig;
import io.autoint.enums.IntegrationScopeType;
import io.autoint.enums.IntegrationType;

public interface ScopedIntegrationConfigRepository extends JpaRepository<ScopedIntegrationConfig, UUID> {

	Optional<ScopedIntegrationConfig> findByScopeTypeAndScopeIdAndIntegrationType(
			IntegrationScopeType scopeType,
			UUID scopeId,
			IntegrationType integrationType);

	void deleteByScopeTypeAndScopeIdAndIntegrationType(
			IntegrationScopeType scopeType,
			UUID scopeId,
			IntegrationType integrationType);
}
