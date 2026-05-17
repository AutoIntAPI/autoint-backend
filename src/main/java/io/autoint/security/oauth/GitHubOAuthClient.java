package io.autoint.security.oauth;

public interface GitHubOAuthClient {
    OAuthIdentity fetchIdentityFromCode(String code);
}
