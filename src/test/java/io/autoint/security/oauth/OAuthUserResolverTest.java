package io.autoint.security.oauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.autoint.enums.UserRoleName;
import io.autoint.exception.BadRequestException;
import io.autoint.model.entity.User;
import io.autoint.repository.UserRepository;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

@DataJpaTest
class OAuthUserResolverTest {

    @Autowired
    private UserRepository userRepository;

    @Test
    void resolve_existingByGithubId_updatesLastLogin() {
        OAuthUserResolver resolver = new OAuthUserResolver(userRepository);

        User user = User.builder()
                .email("alice@test.com")
                .githubId("123")
                .emailVerified(true)
                .roles(Set.of(UserRoleName.USER))
                .build();
        userRepository.saveAndFlush(user);

        User resolved = resolver.resolve(new OAuthIdentity("github", "123", "alice@test.com", true, "Alice", null));
        assertThat(resolved.getGithubId()).isEqualTo("123");
        assertThat(resolved.getLastLoginAt()).isNotNull();
    }

    @Test
    void resolve_missingVerifiedEmail_throwsBadRequest() {
        OAuthUserResolver resolver = new OAuthUserResolver(userRepository);

        assertThrows(BadRequestException.class,
                () -> resolver.resolve(new OAuthIdentity("github", "123", null, false, "Alice", null)));
    }
}
