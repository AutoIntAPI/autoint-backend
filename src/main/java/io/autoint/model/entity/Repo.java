package io.autoint.model.entity;

import io.autoint.enums.RepoProvider;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "repos", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"provider", "full_name"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Repo {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RepoProvider provider;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    // revise -> 3 new branches or one branch
    @Column(nullable = false)
    private String defaultBranch;

    // ⚠️ REVIEW LATER: secret storage strategy is not decided. This stores only a reference, never a raw token.
    // check to remove
    @Column
    private String accessTokenRef;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    // mappedBy = "repo" means ProjectRepo.repo owns the FK, so this side is inverse/non-owning.
    @Builder.Default
    @OneToMany(mappedBy = "repo")
    private List<ProjectRepo> projectRepos = new ArrayList<>();
}