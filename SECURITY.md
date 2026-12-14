# Security Architecture & Hardening Guide — DocFlow

## 1. Authentication & Token Security
- **Stateless JWT (HS256):** Issued by `JwtService` (`jjwt 0.12.5`) using a configurable secret validated at startup to be at least 32 bytes (256 bits). In `prod`, `ProductionConfigValidator` fails fast if placeholder dev secrets are present.
- **Expiration & Filter Validation:** `JwtAuthenticationFilter` parses tokens safely, checks signature and expiration (`isTokenExpired`), rejects malformed or expired tokens cleanly, and clears `SecurityContextHolder`. Expired or forged tokens yield `HTTP 401`.
- **Password Storage:** Passwords are salted and hashed with **BCrypt (cost factor 12)** via `PasswordConfig`. Plaintext passwords are never persisted or logged.
- **Anti-Enumeration:** `AuthService.login` returns identical `HTTP 401` (`Invalid credentials or expired session`) responses for unknown emails and wrong passwords. Duplicate email registrations return `HTTP 409 Conflict` with email normalization (`trim().toLowerCase()`).

## 2. Authorization & Role-Based Access Control (RBAC)
- **Roles:** `CUSTOMER` and `ADMIN` enforced at both URL-pattern level (`SecurityConfig`) and method level (`@EnableMethodSecurity` + `@PreAuthorize("hasRole('ADMIN')")` in `AdminController`).
- **Authenticated Principal Binding:** Controllers resolve the caller's identity exclusively from Spring Security's verified `Authentication` principal rather than re-parsing raw `Authorization` headers.
- **Frontend Route Guards:** `App.tsx` wraps authenticated pages in `ProtectedRoute` and `/admin` in `AdminRoute`, redirecting unauthorized users client-side. Backend RBAC remains the authoritative boundary.

## 3. Document Ownership & Storage Protection
- **Per-Document Ownership Validation:** Every read, status check, result fetch, confirm-upload, download URL request, retry, and delete validates `document.getUser().getId().equals(user.getId())` (with `ADMIN` permitted where designed, returning `HTTP 403 Forbidden` otherwise).
- **Private S3 + Short-Lived Presigned URLs:** S3 buckets must block all public access. Upload and download access use presigned URLs with configurable short expiration (`app.aws.s3.presign-expiration-minutes`, default `15` minutes) and server-side AES-256 encryption.
- **Upload & Path Traversal Hardening:**
  - Server-side allowlist restricts uploads to `application/pdf`, `image/png`, `image/jpeg`, `image/jpg` and `<= 52,428,800` bytes (50 MB).
  - `DocumentService.validateFileName` rejects `..`, `/`, `\`, leading `.`, null bytes, control characters, and reserved filesystem characters.
  - `DocumentController` validates `documentId` path parameters (`^[A-Za-z0-9_-]{2,100}$`) and clamps pagination `size` (`1..100`).
  - When `app.aws.s3.strict-validation=true`, `DocumentProcessingWorker` checks S3 `HeadObject` size bounds and inspects magic bytes (`Range: bytes=0-15`) for `%PDF-`, PNG, and JPEG signatures before running Textract.

## 4. Transport, Headers, CORS & Rate Limiting
- **HTTP Security Headers:** Configured in `SecurityConfig` (`X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin`, `Permissions-Policy`, `Cache-Control: no-store`, CSP `default-src 'self'; frame-ancestors 'none'`) and `frontend/nginx.conf`.
- **CORS:** Restricted to explicit origins configured in `app.cors.allowed-origins` with constrained HTTP methods and headers.
- **Rate Limiting:** `RateLimitFilter` applies IP-scoped fixed-window throttling on `POST /api/v1/auth/login`, `POST /api/v1/auth/register`, and `POST /api/v1/documents/upload-url`, returning `HTTP 429` with `Retry-After`.

## 5. Secrets Management & Logging Hygiene
- Credentials, `JWT_SECRET`, RDS passwords, and AWS resource ARNs/URLs are injected via environment variables.
- Structured worker metric logs include only `documentId`, `jobId`, and event/count attributes—never AWS keys, presigned query tokens, passwords, or full OCR text.

## 6. Known Security Limitations
- **In-Memory Rate Limiter:** `RateLimitFilter` tracks counts per JVM instance; multi-instance production deployments should also place AWS WAF or API Gateway throttling in front of the ALB.
- **Browser Token Storage:** The SPA stores JWTs in `localStorage` for stateless API compatibility; strict XSS prevention (no `dangerouslySetInnerHTML`, CSP headers) is required alongside consideration of `HttpOnly` cookie sessions in future hardening.
- **Live AWS Controls Untested Here:** Real IAM policies, S3 public-access blocks, KMS keys, and RDS TLS enforcement require provisioning an active AWS account.
