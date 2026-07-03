package io.autoint.repository.organization;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.autoint.entity.OrganizationMember;
import io.autoint.enums.OrganizationMemberRole;

public interface OrganizationMemberRepository extends JpaRepository<OrganizationMember, UUID> {

    Optional<OrganizationMember> findByOrganizationIdAndUserId(UUID organizationId, UUID userId);

    boolean existsByOrganizationIdAndUserId(UUID organizationId, UUID userId);

    @Query("""
            SELECT CASE WHEN COUNT(m) > 0 THEN true ELSE false END
            FROM OrganizationMember m
            WHERE m.user.id = :userId
              AND m.organization.id IN (
                  SELECT a.project.organization.id
                  FROM ProjectRepoAttachment a
                  JOIN PullRequest pr ON pr.repo.id = a.repo.id
                  WHERE pr.id = :prId
              )
            """)
    boolean existsByUserIdAndPullRequestProjectOrganization(
            @Param("userId") UUID userId,
            @Param("prId") UUID prId);

    boolean existsByOrganizationIdAndUserIdAndRole(UUID organizationId, UUID userId, OrganizationMemberRole role);

    List<OrganizationMember> findAllByOrganizationId(UUID organizationId);

    List<OrganizationMember> findAllByUserId(UUID userId);

    void deleteByOrganizationIdAndUserId(UUID organizationId, UUID userId);
}
