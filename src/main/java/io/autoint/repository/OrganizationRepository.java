package io.autoint.repository;

import io.autoint.model.entity.Organization;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {


    List<Organization> findAllByMembers_UserId(UUID userId);
}
