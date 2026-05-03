package io.autoint.repository;

import io.autoint.enums.OrgRole;
import io.autoint.model.entity.OrganizationMember;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrganizationMemberRepository extends JpaRepository<OrganizationMember, UUID> {

    Optional<OrganizationMember> findByOrganizationIdAndUserId(UUID organizationId, UUID userId);

    boolean existsByOrganizationIdAndUserId(UUID organizationId, UUID userId);

    List<OrganizationMember> findByOrganizationId(UUID organizationId);

    List<OrganizationMember> findByUserId(UUID userId);

    @Query("SELECT m.role FROM OrganizationMember m WHERE m.organization.id = :orgId AND m.userId = :userId")
    Optional<OrgRole> findRoleByOrgIdAndUserId(@Param("orgId") UUID orgId, @Param("userId") UUID userId);
    @Query("SELECT m.organization.id FROM OrganizationMember m WHERE m.user.id = :userId")
    List<UUID> findOrganizationIdsByUserId(@Param("userId") UUID userId);

    @Query("SELECT COUNT(m) > 0 FROM OrganizationMember m WHERE m.organization.id IN :organizationIds AND m.user.id = :userId")
    boolean existsByOrganizationIdInAndUserId(@Param("organizationIds") List<UUID> organizationIds, @Param("userId") UUID userId);
}