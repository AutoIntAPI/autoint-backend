package io.autoint.security.oauth.resolver;

import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;

import io.autoint.entity.User;
import io.autoint.enums.UserRoleName;
import io.autoint.repository.user.UserRepository;
import io.autoint.security.oauth.model.OAuthIdentity;
import io.autoint.service.organization.OrganizationService;

@Service
public class GoogleOAuthUserResolver extends AbstractOAuthUserResolver {

    public GoogleOAuthUserResolver(UserRepository userRepository, OrganizationService organizationService) {
        super(userRepository, organizationService);
    }

    @Override
    protected Optional<User> findByProviderId(String providerUserId) {
        return userRepository.findByGoogleId(providerUserId);
    }

    @Override
    protected String currentProviderId(User user) {
        return user.getGoogleId();
    }

    @Override
    protected void linkProviderIdentity(User user, String providerUserId) {
        user.setGoogleId(providerUserId);
    }

    @Override
    protected User buildNewUser(String normalizedEmail, OAuthIdentity identity) {
        return User.builder()
                .email(normalizedEmail)
                .googleId(identity.providerUserId())
                .displayName(identity.displayName())
                .avatarUrl(identity.avatarUrl())
                .emailVerified(true)
                .roles(Set.of(UserRoleName.USER))
                .build();
    }

    @Override
    protected String identityConflictMessage() {
        return "Google identity conflict for this email.";
    }

    @Override
    protected void afterLinkExistingUser(User user) {
        user.setEmailVerified(true);
    }
}
