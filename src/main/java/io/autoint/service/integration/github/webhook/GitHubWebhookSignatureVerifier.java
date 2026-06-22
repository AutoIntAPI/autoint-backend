package io.autoint.service.integration.github.webhook;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class GitHubWebhookSignatureVerifier {

	private static final String HMAC_SHA256 = "HmacSHA256";

	public boolean isValid(String payload, String signatureHeader, String secret) {
		if (payload == null || signatureHeader == null || !signatureHeader.startsWith("sha256=")
				|| secret == null || secret.isBlank()) {
			return false;
		}

		try {
			Mac mac = Mac.getInstance(HMAC_SHA256);
			mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
			byte[] computedHash = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
			String computedHex = "sha256=" + HexFormat.of().formatHex(computedHash);
			return MessageDigest.isEqual(
					computedHex.getBytes(StandardCharsets.UTF_8),
					signatureHeader.getBytes(StandardCharsets.UTF_8));
		} catch (NoSuchAlgorithmException | InvalidKeyException ex) {
			log.error("HMAC-SHA256 computation failed", ex);
			return false;
		}
	}
}
