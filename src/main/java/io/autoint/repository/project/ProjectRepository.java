package io.autoint.repository.project;

import io.autoint.entity.Project;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectRepository extends JpaRepository<Project, UUID> {

    List<Project> findByOrganizationId(UUID organizationId);

    boolean existsByIdAndOrganization_Id(UUID id, UUID organizationId);
}
