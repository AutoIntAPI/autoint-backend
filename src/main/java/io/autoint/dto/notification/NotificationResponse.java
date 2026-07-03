package io.autoint.dto.notification;

import java.time.OffsetDateTime;
import java.util.UUID;

import io.autoint.enums.NotificationType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationResponse {
    private UUID id;
    private NotificationType type;
    private String title;
    private String description;
    private boolean read;
    private OffsetDateTime createdAt;
}
