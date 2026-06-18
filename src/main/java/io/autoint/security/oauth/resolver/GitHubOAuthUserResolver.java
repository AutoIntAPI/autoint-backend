package io.autoint.security.oauth.resolver;

import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;

import io.autoint.enums.UserRoleName;
import io.autoint.entity.User;
import io.autoint.repository.user.UserRepository;
import io.autoint.security.oauth.model.OAuthIdentity;
import io.autoint.service.organization.OrganizationService;

@Service
public class GitHubOAuthUserResolver extends AbstractOAuthUserResolver {

    public GitHubOAuthUserResolver(UserRepository userRepository, OrganizationService organizationService) {
        super(userRepository, organizationService);
    }

    @Override
    protected Optional<User> findByProviderId(String providerUserId) {
        return userRepository.findByGithubId(providerUserId);
    }

    @Override
    protected String currentProviderId(User user) {
        return user.getGithubId();
    }

    @Override
    protected void linkProviderIdentity(User user, String providerUserId) {
        user.setGithubId(providerUserId);
    }

    @Override
    protected User buildNewUser(String normalizedEmail, OAuthIdentity identity) {
        return User.builder()
                .email(normalizedEmail)
                .githubId(identity.providerUserId())
                .displayName(identity.displayName())
                .avatarUrl(identity.avatarUrl())
                .emailVerified(true)
                .roles(Set.of(UserRoleName.USER))
                .build();
    }

    @Override
    protected String identityConflictMessage() {
        return "GitHub identity conflict for this email.";
    }
}
