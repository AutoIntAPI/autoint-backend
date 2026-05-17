package io.autoint.security.oauth;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.enums.UserRoleName;
import io.autoint.enums.UserStatus;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.ConflictException;
import io.autoint.exception.ForbiddenException;
import io.autoint.model.entity.User;
import io.autoint.repository.UserRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OAuthUserResolver {

    private final UserRepository userRepository;

    @Transactional
    public User resolve(OAuthIdentity identity) {
        if (identity.providerUserId() == null || identity.providerUserId().isBlank()) {
            throw new BadRequestException("OAuth provider user id is missing.");
        }

        Optional<User> byGitHubId = userRepository.findByGithubId(identity.providerUserId());
        if (byGitHubId.isPresent()) {
            User user = byGitHubId.get();
            requireActive(user);
            touchLogin(user);
            return userRepository.save(user);
        }

        if (identity.email() == null || identity.email().isBlank() || !identity.emailVerified()) {
            throw new BadRequestException("Verified email is required to complete OAuth sign-in.");
        }

        String normalizedEmail = normalize(identity.email());
        Optional<User> byEmail = userRepository.findByEmail(normalizedEmail);
        if (byEmail.isPresent()) {
            User user = byEmail.get();
            requireActive(user);
            if (user.getGithubId() != null && !user.getGithubId().equals(identity.providerUserId())) {
                throw new ConflictException("GitHub identity conflict for this email.");
            }
            user.setGithubId(identity.providerUserId());
            if (user.getAvatarUrl() == null && identity.avatarUrl() != null) {
                user.setAvatarUrl(identity.avatarUrl());
            }
            if (user.getDisplayName() == null && identity.displayName() != null) {
                user.setDisplayName(identity.displayName());
            }
            touchLogin(user);
            return userRepository.save(user);
        }

        User newUser = User.builder()
                .email(normalizedEmail)
                .githubId(identity.providerUserId())
                .displayName(identity.displayName())
                .avatarUrl(identity.avatarUrl())
                .emailVerified(true)
                .roles(Set.of(UserRoleName.USER))
                .build();
        touchLogin(newUser);
        return userRepository.save(newUser);
    }

    private void requireActive(User user) {
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ForbiddenException("User account is inactive.");
        }
    }

    private void touchLogin(User user) {
        user.setLastLoginAt(LocalDateTime.now());
    }

    private String normalize(String email) {
        return email.trim().toLowerCase();
    }
}
