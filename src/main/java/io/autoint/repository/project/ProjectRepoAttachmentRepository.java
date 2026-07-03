package io.autoint.repository.project;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.autoint.entity.ProjectRepoAttachment;
import io.autoint.entity.Repo;
import io.autoint.enums.RepoProvider;

public interface ProjectRepoAttachmentRepository extends JpaRepository<ProjectRepoAttachment, UUID> {
	List<ProjectRepoAttachment> findByRepo( Repo repo);

	boolean existsByProject_IdAndRepo_Id(UUID projectId, UUID repoId);

	Optional<ProjectRepoAttachment> findByProject_IdAndRepo_Id(UUID projectId, UUID repoId);

	void deleteByProject_IdAndRepo_Id(UUID projectId, UUID repoId);

	@Query("SELECT r FROM ProjectRepoAttachment a JOIN a.repo r LEFT JOIN FETCH r.githubInstallation WHERE a.project.id = :projectId ORDER BY a.attachedAt DESC")
	List<Repo> findReposByProjectId(@Param("projectId") UUID projectId);

	@Query("SELECT r FROM ProjectRepoAttachment a JOIN a.repo r LEFT JOIN FETCH r.githubInstallation WHERE a.project.id = :projectId AND r.provider = :provider ORDER BY a.attachedAt DESC")
	List<Repo> findReposByProjectIdAndProvider(@Param("projectId") UUID projectId,
			@Param("provider") RepoProvider provider);

	@Query("SELECT COUNT(a) FROM ProjectRepoAttachment a WHERE a.repo.id = :repoId")
	long countByRepoId(@Param("repoId") UUID repoId);

	@Query("SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END FROM ProjectRepoAttachment a WHERE a.repo.id = :repoId AND a.project.isPublic = true")
	boolean existsPublicProjectForRepo(@Param("repoId") UUID repoId);

	@Query("SELECT a.project.id FROM ProjectRepoAttachment a WHERE a.repo.id = :repoId")
	List<UUID> findProjectIdsByRepoId(@Param("repoId") UUID repoId);

	@Query("SELECT a.project.id FROM ProjectRepoAttachment a JOIN PullRequest pr ON pr.repo.id = a.repo.id WHERE pr.id = :prId")
	List<UUID> findProjectIdsByPullRequestId(@Param("prId") UUID prId);

	@Query("SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END FROM ProjectRepoAttachment a WHERE a.project.id = :projectId AND a.repo.fullName = :fullName")
	boolean existsByProjectIdAndRepoFullName(@Param("projectId") UUID projectId, @Param("fullName") String fullName);

	@Query("SELECT a.repo FROM ProjectRepoAttachment a WHERE a.project.id = :projectId AND a.repo.fullName = :fullName")
	Optional<Repo> findRepoByProjectIdAndFullName(@Param("projectId") UUID projectId,
			@Param("fullName") String fullName);
}
