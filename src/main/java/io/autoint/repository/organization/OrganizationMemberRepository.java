package io.autoint.repository.organization;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import io.autoint.enums.OrganizationMemberRole;
import io.autoint.entity.OrganizationMember;

@Repository
public interface OrganizationMemberRepository extends JpaRepository<OrganizationMember, UUID> {

    Optional<OrganizationMember> findByOrganizationIdAndUserId(UUID organizationId, UUID userId);

    boolean existsByOrganizationIdAndUserId(UUID organizationId, UUID userId);

    boolean existsByOrganizationIdAndUserIdAndRole(UUID organizationId, UUID userId, OrganizationMemberRole role);

    List<OrganizationMember> findAllByOrganizationId(UUID organizationId);

    List<OrganizationMember> findAllByUserId(UUID userId);

    void deleteByOrganizationIdAndUserId(UUID organizationId, UUID userId);
}
