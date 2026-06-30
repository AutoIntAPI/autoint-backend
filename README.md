# AutoInt Backend

## Local OAuth setup for other developers

Google and GitHub sign-in will fail with `401 invalid_client` unless the developer has the same OAuth app credentials and matching redirect URIs configured locally.

### Required local files

- `.env` copied from `.env.example` and filled with real secrets
- `gpautoint-pkcs8.pem` if GitHub App features are used

### Required `.env` values

```bash
SPRING_APPLICATION_NAME=autoint
DB_DRIVER_CLASS_NAME=org.postgresql.Driver
DB_URL=jdbc:postgresql://localhost:5432/demo
DB_USERNAME=demo
DB_PASSWORD=demo
SPRING_JPA_HIBERNATE_DDL_AUTO=create
SPRING_JPA_SHOW_SQL=false

MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=...
MAIL_PASSWORD=...
MAIL_SMTP_AUTH=true
MAIL_SMTP_STARTTLS_ENABLE=true

SPRING_SERVLET_MULTIPART_MAX_FILE_SIZE=5MB
SPRING_SERVLET_MULTIPART_MAX_REQUEST_SIZE=5MB

AUTOINT_INVITATION_EXPIRY_DAYS=7
APP_BASE_URL=https://autoint.loca.lt
AUTOINT_EMAIL_VERIFICATION_TOKEN_EXPIRATION_HOURS=24
AUTOINT_AVATAR_MAX_SIZE_BYTES=5242880

INTERNAL_PR_SERVICE_BASE_URL=http://localhost:8081
INTERNAL_PR_SERVICE_ACT_PATH=/act
INTERNAL_PR_SERVICE_CONNECT_TIMEOUT=5s
INTERNAL_PR_SERVICE_READ_TIMEOUT=15s

GOOGLE_OAUTH_CLIENT_ID=...
GOOGLE_OAUTH_CLIENT_SECRET=...
GOOGLE_OAUTH_REDIRECT_URI=http://localhost:5173/oauth/google/callback

GITHUB_APP_ID=...
GITHUB_APP_SLUG=...
GITHUB_PRIVATE_KEY_PATH=./gpautoint-pkcs8.pem
GITHUB_WEBHOOK_SECRET=...

GITHUB_APP_CLIENT_ID=...
GITHUB_APP_CLIENT_SECRET=...
GITHUB_OAUTH_REDIRECT_URI=http://localhost:5173/oauth/github/callback

AUTOINT_JWT_SECRET=...
AUTOINT_JWT_EXPIRATION=86400
AUTOINT_JWT_REFRESH_EXPIRATION=604800

SPRINGDOC_API_DOCS_PATH=/api-docs
SPRINGDOC_SWAGGER_UI_PATH=/swagger-ui.html
SPRINGDOC_SWAGGER_UI_TAGS_SORTER=alpha
SPRINGDOC_SWAGGER_UI_OPERATIONS_SORTER=alpha
SPRINGDOC_SHOW_ACTUATOR=false

DEBUG=false
LOGGING_LEVEL_ROOT=INFO
LOGGING_LEVEL_IO_AUTOINT=INFO
LOGGING_LEVEL_TOMCAT_HTTP11=WARN
LOGGING_LEVEL_WELCOME_PAGE=ERROR
LOGGING_STACKTRACE_LINES=5
```

`DEBUG=false` is intentional for production-like runs. Spring Boot treats a generic `DEBUG` environment variable with any non-false value as a request for framework debug logging.

### Provider dashboard settings

Use these redirect URIs in the provider dashboards for local development:

- Google OAuth redirect URI: `http://localhost:5173/oauth/google/callback`
- GitHub OAuth redirect URI: `http://localhost:5173/oauth/github/callback`

These must match the values used by the backend. The application now loads `.env` directly via `spring.config.import`, so `application.yaml` only contains placeholders.

### What to send to another developer

- The repository
- A filled `.env` file through a secure channel
- The GitHub private key file referenced by `GITHUB_PRIVATE_KEY_PATH` if GitHub App integration is needed

Do not commit `.env` or `.pem` files. They are already ignored by Git.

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

### 4) Restart app

The key is loaded during application startup, so restart the backend after changing key files or env values.


adding deploy using github actions
