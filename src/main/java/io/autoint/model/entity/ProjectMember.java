package io.autoint.model.entity;

import io.autoint.enums.ProjectMemberStatus;
import io.autoint.enums.ProjectRole;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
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
@Table(name = "project_members", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"project_id", "user_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProjectMember {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(nullable = false)
    private UUID userId;

    // ⚠️ REVIEW LATER: decide whether to always source email from user service instead of storing snapshot.
    @Column
    private String email;

    // ⚠️ REVIEW LATER: decide whether to always source fullName from user service instead of storing snapshot.
    @Column
    private String fullName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProjectRole projectRole;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProjectMemberStatus status;

    // ⚠️ REVIEW LATER: granular permissions model is not finalized. Align with auth module before expanding usage.
    @Builder.Default
    @ElementCollection
    @CollectionTable(name = "project_member_permissions", joinColumns = @JoinColumn(name = "project_member_id"))
    @Column(name = "permission")
    private List<String> permissions = new ArrayList<>();

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant joinedAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;
}