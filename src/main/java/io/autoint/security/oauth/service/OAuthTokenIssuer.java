package io.autoint.security.oauth.service;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Service;

import io.autoint.model.dto.TokenPair;
import io.autoint.model.entity.User;
import io.autoint.security.jwt.JwtService;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OAuthTokenIssuer {

    private final UserDetailsService userDetailsService;
    private final JwtService jwtService;

    public TokenPair issue(User user) {
        var userDetails = userDetailsService.loadUserByUsername(user.getEmail());
        var authentication = new UsernamePasswordAuthenticationToken(
                userDetails,
                null,
                userDetails.getAuthorities());
        return jwtService.generateTokenPair(authentication);
    }
}
