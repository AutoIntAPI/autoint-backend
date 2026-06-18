package io.autoint.config;

import java.io.IOException;
import java.io.InputStream;
import java.security.interfaces.RSAPrivateKey;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.converter.RsaKeyConverters;

@Configuration
public class GitHubKeyConfig {

    @Bean("githubAppPrivateKey")
    public RSAPrivateKey githubAppPrivateKey(GitHubAppProperties props) {
        try (InputStream inputStream = props.getPrivateKey().getInputStream()) {
            return RsaKeyConverters.pkcs8().convert(inputStream);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read GitHub App private key", ex);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to parse GitHub App private key", ex);
        }
    }
}
