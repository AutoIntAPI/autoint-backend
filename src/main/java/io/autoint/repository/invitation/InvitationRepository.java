package io.autoint.repository.invitation;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import io.autoint.entity.Invitation;
import io.autoint.enums.InvitationStatus;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

	Optional<Invitation> findByToken(String token);

	List<Invitation> findByEmail(String email);

	List<Invitation> findByProjectIdAndStatusOrderByCreatedAtDesc(UUID projectId, InvitationStatus status);

	List<Invitation> findByOrganizationIdAndProjectIdIsNullAndStatusOrderByCreatedAtDesc(UUID organizationId,
			InvitationStatus status);

	boolean existsByProjectIdAndEmailAndStatus(UUID projectId, String email, InvitationStatus status);

	boolean existsByOrganizationIdAndProjectIdIsNullAndEmailAndStatus(UUID organizationId, String email,
			InvitationStatus status);

	Optional<Invitation> findByProjectIdAndEmail(UUID projectId, String email);

	Optional<Invitation> findByOrganizationIdAndProjectIdIsNullAndEmail(UUID organizationId, String email);
}
