# AutoInt Backend

## Convert GitHub App Private Key to Spring Boot Format

Spring Boot (`RsaKeyConverters.pkcs8()`) expects an RSA private key in **PEM PKCS#8** format:

- Header must be: `-----BEGIN PRIVATE KEY-----`
- Not: `-----BEGIN RSA PRIVATE KEY-----`

### 1) Convert GitHub key to PKCS#8

If your downloaded key is `gpautoint.pem` and starts with `BEGIN RSA PRIVATE KEY`, run:

```bash
openssl pkcs8 -topk8 -inform PEM -outform PEM -nocrypt \
  -in gpautoint.pem \
  -out gpautoint-pkcs8.pem
```

### 2) Verify output format

```bash
head -n 1 gpautoint-pkcs8.pem
```

Expected output:

```text
-----BEGIN PRIVATE KEY-----
```

### 3) Point the app to the converted file

In `.env`:

```bash
GITHUB_PRIVATE_KEY_PATH=./gpautoint-pkcs8.pem
```

In `application.yaml` (already supported):

```yaml
autoint:
  github:
    private-key: file:${GITHUB_PRIVATE_KEY_PATH:./gpautoint-pkcs8.pem}
```

### 4) Restart app

The key is loaded during application startup, so restart the backend after changing key files or env values.

