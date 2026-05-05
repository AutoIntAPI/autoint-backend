package io.autoint.security.context;

import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.UserNotFoundException;
import io.autoint.model.entity.Organization;
import io.autoint.model.entity.User;
import io.autoint.repository.UserRepository;
import java.util.UUID;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class AuthenticatedUserContextService {

    private final UserRepository userRepository;

    public AuthenticatedUserContextService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public UUID getCurrentUserId() {
        return getCurrentUser().getId();
    }

    /**
     * Returns the ID of the first organization the current user belongs to.
     * Users typically belong to one organization; if they belong to none, throws ForbiddenActionException.
     */
    public UUID getCurrentOrganizationId() {
        return getCurrentUser().getOrganizations().stream()
                .findFirst()
                .map(Organization::getId)
                .orElseThrow(() -> new ForbiddenActionException("Current user is not linked to an organization."));
    }

    private User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
            || !authentication.isAuthenticated()
            || authentication instanceof AnonymousAuthenticationToken) {
            throw new ForbiddenActionException("Unauthenticated request.");
        }

        String username = authentication.getName();
        return userRepository.findByUsername(username)
            .orElseThrow(() -> new UserNotFoundException("Authenticated user not found: " + username));
    }
}
