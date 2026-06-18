package io.autoint.security.context;

import java.util.UUID;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import io.autoint.entity.Organization;
import io.autoint.entity.User;
import io.autoint.exception.ForbiddenException;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.user.UserRepository;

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
     * Users typically belong to one organization; if they belong to none, throws
     * ForbiddenException.
     */
    public UUID getCurrentOrganizationId() {
        return getCurrentUser().getOrganizations().stream()
                .findFirst()
                .map(Organization::getId)
                .orElseThrow(() -> new ForbiddenException("Current user is not linked to an organization."));
    }

    private User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new ForbiddenException("Unauthenticated request.");
        }

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("Authenticated user not found: " + email));
    }
}
