package io.autoint.security.context;

import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.UserNotFoundException;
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

    public UUID getCurrentOrganizationId() {
        UUID orgId = getCurrentUser().getOrganizationId();
        if (orgId == null) {
            throw new ForbiddenActionException("Current user is not linked to an organization.");
        }
        return orgId;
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
