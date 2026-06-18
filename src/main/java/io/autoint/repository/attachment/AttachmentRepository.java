package io.autoint.repository.attachment;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.entity.Attachment;
import io.autoint.enums.AttachmentServiceOwner;

public interface AttachmentRepository extends JpaRepository<Attachment, UUID> {

    List<Attachment> findByOwnerIdAndServiceOwner(UUID ownerId, AttachmentServiceOwner serviceOwner);

    @Modifying
    @Transactional
    void deleteByOwnerIdAndServiceOwner(UUID ownerId, AttachmentServiceOwner serviceOwner);

    Optional<AttachmentMetadata> findMetadataById(UUID id);

    interface AttachmentMetadata {
        UUID getId();

        String getFilename();

        String getMimeType();

        AttachmentServiceOwner getServiceOwner();

        UUID getOwnerId();

        String getSecurityToken();

        Instant getCreatedAt();
    }
}
