package io.autoint.model.entity;

import io.autoint.enums.OrgMemberStatus;
import io.autoint.enums.OrgRole;
import jakarta.persistence.Column;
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
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "organization_members", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"organization_id", "user_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrganizationMember {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Column(nullable = false)
    private UUID userId;

    @Column(nullable = false)
    private String email;

    // ⚠️ REVIEW LATER: fullName is stored at invite time. Decide if it should sync with user profile updates.
    // If a user can have multiple roles in the same org,
    // the current unique constraint (organization_id, user_id) would prevent that —
    // it only allows one record per user per org. This needs a decision before moving forward.
    @Column
    private String fullName;

    // review: user may have more than one role in same organization
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrgRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrgMemberStatus status;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant joinedAt;
}