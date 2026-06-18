package io.autoint.repository.invitation;

import io.autoint.enums.InvitationStatus;
import io.autoint.entity.Invitation;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

    Optional<Invitation> findByToken(String token);

    List<Invitation> findByEmail(String email);

    List<Invitation> findByProjectIdAndStatusOrderByCreatedAtDesc(UUID projectId, InvitationStatus status);

    boolean existsByProjectIdAndEmailAndStatus(UUID projectId, String email, InvitationStatus status);

    Optional<Invitation> findByProjectIdAndEmail(UUID projectId, String email);
}
