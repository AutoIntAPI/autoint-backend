package io.autoint.event;

import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class PRCommentAddedEvent {
    private final UUID commentId;
    private final UUID prId;
    private final UUID authorId;
    private final List<UUID> mentions;
}
