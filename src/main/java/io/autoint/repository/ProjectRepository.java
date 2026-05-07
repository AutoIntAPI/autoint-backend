package io.autoint.repository;

import io.autoint.model.entity.Project;
import io.autoint.model.entity.Repo;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectRepository extends JpaRepository<Project, UUID> {

    List<Project> findByOrganizationId(UUID organizationId);

    List<Project> findByRepos(Repo repo);

    boolean existsByIdAndOrganization_Id(UUID id, UUID organizationId);
}