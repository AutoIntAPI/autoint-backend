package io.autoint.service.attachment;

import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.enums.AttachmentServiceOwner;
import io.autoint.exception.ForbiddenException;
import io.autoint.exception.NotFoundException;
import io.autoint.dto.attachment.AttachmentUploadRequest;
import io.autoint.dto.attachment.AttachmentDownloadResult;
import io.autoint.dto.attachment.AttachmentResponse;
import io.autoint.entity.Attachment;
import io.autoint.repository.attachment.AttachmentRepository;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@Transactional(readOnly = true)
public class AttachmentService {

    private final AttachmentRepository attachmentRepository;

    public AttachmentService(AttachmentRepository attachmentRepository) {
        this.attachmentRepository = attachmentRepository;
    }

    @Transactional
    public AttachmentResponse upload(AttachmentUploadRequest request, byte[] data) {
        Attachment attachment = Attachment.builder()
            .filename(request.filename())
            .mimeType(request.mimeType())
            .serviceOwner(request.serviceOwner())
            .ownerId(request.ownerId())
            .securityToken(UUID.randomUUID().toString())
            .data(data)
            .createdAt(Instant.now())
            .build();

        Attachment saved = attachmentRepository.save(attachment);
        return mapToResponse(saved);
    }

    public AttachmentDownloadResult download(UUID id, String securityToken) {
        Attachment attachment = attachmentRepository.findById(id)
            .orElseThrow(() -> new NotFoundException("Attachment not found: " + id));

        if (!attachment.getSecurityToken().equals(securityToken)) {
            throw new ForbiddenException("Attachment token mismatch.");
        }

        return new AttachmentDownloadResult(attachment.getData(), attachment.getMimeType(), attachment.getFilename());
    }

    @Transactional
    public AttachmentResponse replace(UUID id, String securityToken, byte[] newData) {
        Attachment attachment = attachmentRepository.findById(id)
            .orElseThrow(() -> new NotFoundException("Attachment not found: " + id));

        if (!attachment.getSecurityToken().equals(securityToken)) {
            throw new ForbiddenException("Attachment token mismatch.");
        }

        attachment.setData(newData);
        attachment.setSecurityToken(UUID.randomUUID().toString());

        Attachment saved = attachmentRepository.save(attachment);
        return mapToResponse(saved);
    }

    @Transactional
    public void deleteByOwner(UUID ownerId, AttachmentServiceOwner serviceOwner) {
        attachmentRepository.deleteByOwnerIdAndServiceOwner(ownerId, serviceOwner);
    }

    private AttachmentResponse mapToResponse(Attachment attachment) {
        String previewUrl = "/api/attachments/" + attachment.getId() + "?token=" + attachment.getSecurityToken();
        return new AttachmentResponse(
            attachment.getId(),
            attachment.getFilename(),
            attachment.getMimeType(),
            attachment.getServiceOwner(),
            attachment.getOwnerId(),
            attachment.getCreatedAt(),
            previewUrl
        );
    }
}
