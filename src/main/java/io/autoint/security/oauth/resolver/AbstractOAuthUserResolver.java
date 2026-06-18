package io.autoint.security.oauth.resolver;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.transaction.annotation.Transactional;

import io.autoint.entity.User;
import io.autoint.enums.UserStatus;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.ConflictException;
import io.autoint.exception.ForbiddenException;
import io.autoint.repository.user.UserRepository;
import io.autoint.security.oauth.model.OAuthIdentity;
import io.autoint.service.organization.OrganizationService;

public abstract class AbstractOAuthUserResolver {

    protected final UserRepository userRepository;
    private final OrganizationService organizationService;

    protected AbstractOAuthUserResolver(UserRepository userRepository, OrganizationService organizationService) {
        this.userRepository = userRepository;
        this.organizationService = organizationService;
    }

    @Transactional
    public User resolve(OAuthIdentity identity) {
        validateProviderUserId(identity);

        Optional<User> byProviderId = findByProviderId(identity.providerUserId());
        if (byProviderId.isPresent()) {
            User user = byProviderId.get();
            requireActive(user);
            touchLogin(user);
            return saveAndEnsurePersonalOrganization(user);
        }

        validateVerifiedEmail(identity);
        String normalizedEmail = normalize(identity.email());

        Optional<User> byEmail = userRepository.findByEmail(normalizedEmail);
        if (byEmail.isPresent()) {
            User user = byEmail.get();
            requireActive(user);
            assertNoIdentityConflict(user, identity.providerUserId());
            linkProviderIdentity(user, identity.providerUserId());
            enrichProfileIfMissing(user, identity);
            afterLinkExistingUser(user);
            touchLogin(user);
            return saveAndEnsurePersonalOrganization(user);
        }

        User newUser = buildNewUser(normalizedEmail, identity);
        touchLogin(newUser);
        return saveAndEnsurePersonalOrganization(newUser);
    }

    protected void validateProviderUserId(OAuthIdentity identity) {
        if (identity.providerUserId() == null || identity.providerUserId().isBlank()) {
            throw new BadRequestException("OAuth provider user id is missing.");
        }
    }

    protected void validateVerifiedEmail(OAuthIdentity identity) {
        if (identity.email() == null || identity.email().isBlank() || !identity.emailVerified()) {
            throw new BadRequestException("Verified email is required to complete OAuth sign-in.");
        }
    }

    protected void assertNoIdentityConflict(User user, String providerUserId) {
        String existingProviderId = currentProviderId(user);
        if (existingProviderId != null && !existingProviderId.equals(providerUserId)) {
            throw new ConflictException(identityConflictMessage());
        }
    }

    protected void enrichProfileIfMissing(User user, OAuthIdentity identity) {
        if (user.getAvatarUrl() == null && identity.avatarUrl() != null) {
            user.setAvatarUrl(identity.avatarUrl());
        }
        if (user.getDisplayName() == null && identity.displayName() != null) {
            user.setDisplayName(identity.displayName());
        }
    }

    protected void requireActive(User user) {
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ForbiddenException("User account is inactive.");
        }
    }

    protected void touchLogin(User user) {
        user.setLastLoginAt(LocalDateTime.now());
    }

    protected String normalize(String email) {
        return email.trim().toLowerCase();
    }

    protected abstract Optional<User> findByProviderId(String providerUserId);

    protected abstract String currentProviderId(User user);

    protected abstract void linkProviderIdentity(User user, String providerUserId);

    protected abstract User buildNewUser(String normalizedEmail, OAuthIdentity identity);

    protected abstract String identityConflictMessage();

    protected void afterLinkExistingUser(User user) {
        // default no-op
    }

    private User saveAndEnsurePersonalOrganization(User user) {
        User saved = userRepository.save(user);
        organizationService.ensurePersonalOrganization(saved);
        return saved;
    }
}
