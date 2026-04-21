package io.autoint.repository;

import io.autoint.enums.InvitationStatus;
import io.autoint.model.entity.Invitation;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

    Optional<Invitation> findByToken(String token);

    List<Invitation> findByEmail(String email);

    Page<Invitation> findByOrganizationIdAndStatus(UUID organizationId, InvitationStatus status, Pageable pageable);

    Optional<Invitation> findByEmailAndStatus(String email, InvitationStatus status);

    boolean existsByEmailAndStatus(String email, InvitationStatus status);
}
