package io.autoint.repository.pullrequest;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import io.autoint.entity.PRComment;

public interface PRCommentRepository extends JpaRepository<PRComment, UUID> {

    List<PRComment> findByPullRequestId(UUID prId);

    List<PRComment> findByPullRequestIdOrderByCreatedAtAsc(UUID prId);
}
