package io.autoint.security.oauth.client;

import io.autoint.security.oauth.model.OAuthIdentity;

public interface OAuthClient {
    OAuthIdentity fetchIdentityFromCode(String code);
}
