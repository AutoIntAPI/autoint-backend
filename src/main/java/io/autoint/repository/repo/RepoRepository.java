package io.autoint.repository.repo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.autoint.entity.Repo;
import io.autoint.enums.RepoProvider;

public interface RepoRepository extends JpaRepository<Repo, UUID> {

    boolean existsByProviderAndFullName(RepoProvider provider, String fullName);

    Optional<Repo> findByProviderAndFullName(RepoProvider provider, String fullName);

    @Query("SELECT r FROM Repo r WHERE r.provider = :provider ORDER BY r.createdAt DESC")
    List<Repo> findByProviderOrderByCreatedAtDesc(@Param("provider") RepoProvider provider);
}
