package io.autoint.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.autoint.enums.RepoProvider;
import io.autoint.model.entity.Repo;

public interface RepoRepository extends JpaRepository<Repo, UUID> {

    Optional<Repo> findByProviderAndFullName(RepoProvider provider, String fullName);

    @Query("SELECT r FROM Repo r WHERE r.provider = :provider ORDER BY r.createdAt DESC")
    List<Repo> findByProviderOrderByCreatedAtDesc(@Param("provider") RepoProvider provider);
}
