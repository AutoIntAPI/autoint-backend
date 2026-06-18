package io.autoint.security.auth;

import java.util.UUID;

import org.springframework.stereotype.Service;

@Service
public class SessionService {

    public void revokeAllUserSessions(UUID userId) {
        // ⚠️ REVIEW LATER: depends on how auth module implements session/token storage
    }
}
