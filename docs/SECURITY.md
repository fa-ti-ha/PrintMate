# PrintMate security behavior

PrintMate uses session authentication through Spring Security, BCrypt password hashes, URL authorization (including administrator-only pickup recovery), and CSRF protection. `AccountStatusFilter` reloads the account on each authenticated request so disabled/deleted accounts lose access and current roles/profile values take effect.

## Access model

| Surface | Access |
|---|---|
| Homepage, rates, registration, login, API documentation | Public |
| Price quotation and active rates API | Public; POST quote still requires CSRF |
| Customer pages and /api/orders | CUSTOMER, mapped to lab BUYER |
| Operator pages and /api/operator | OPERATOR (SELLER) or ADMIN |
| Admin pages and /api/admin | ADMIN |
| Uploaded document metadata and download | Owner, OPERATOR, or ADMIN |
| Document rename/delete | Owner only; ordered documents cannot be deleted |
| Notification list/read | Recipient only |
| Replacement pickup code | ADMIN only |

The shared `roles` table and `user_roles` join table represent access roles. The primary business role controls interface routing. Public registration always assigns CUSTOMER/BUYER; a supplied role field cannot grant staff access. Administrators provision operators. Existing administrator accounts cannot be disabled/deleted through the management service.

The H2 development console is disabled by default, and its URL is restricted to ADMIN if explicitly enabled. It is not a customer/staff route.

## Passwords and forms

Passwords require at least six characters and cannot exceed BCrypt's 72-byte UTF-8 limit. Email, name, phone, price precision, page ranges, copies, and note lengths are validated. Registration errors remain visible. Production seed account creation is disabled by default and requires explicit environment configuration. The local profile contains demonstration credentials; the login page does not publish or fill those credentials.

CSRF tokens are included by Thymeleaf forms and by `printmateRequest` for AJAX uploads/quotes/notification changes. Login takes `email` and `password`. Unauthorized API requests receive JSON with 401, restricted actions receive 403, malformed input receives 400, missing records receive 404, and conflicting database changes receive 409. Web error pages also use actual HTTP error statuses. Unexpected internal exception details are logged rather than returned to the client.

## PDF handling

The HTTP upload limit is 25 MB. PDFBox parses uploaded bytes and rejects invalid, empty, zero-page, or encrypted PDFs. The filename extension is checked; the caller-provided MIME type is not trusted as proof of content. Files receive random UUID storage names outside static resources. Client path segments/control characters are removed from display filenames, and download headers use encoded ContentDisposition filenames. Storage reads are constrained to the configured directory.

Metadata and downloads enforce ownership. The service checks the configured size limit before reading oversized uploads and writes the exact byte array that PDFBox validated. File writes are cleaned up on transaction rollback. Deleting an unused document removes its stored file after a successful database commit; file cleanup failures are logged. There is no antivirus scanner, checksum feature, encrypted file-at-rest feature, or claim that parsing a PDF makes its contents harmless.

## Pickup and cash

Six-digit codes use SecureRandom, have a default 72-hour validity, and are verified against a BCrypt hash. A customer-readable code is also stored for display and in an owner-visible notification; verification does not fall back to the plaintext field. Five failed attempts lock verification. A dedicated exception preserves failed-attempt counts across requests. Verification and code replacement lock the order row so concurrent requests do not lose attempts or record multiple payments. Replacement codes differ from the previous code. Administrators can issue replacement codes for ready orders and reset lockout/expiry.

A successful verification records the snapshotted order total as a cash payment and completes the order atomically. The web form rejects cash below the amount due. The API's verification action means the authorized operator confirms collecting the exact amount due. This is cash recording, not an online payment gateway. A completed order cannot be verified again, and optimistic versioning plus the one-to-one payment association protect against duplicate settlement.

## Configuration boundaries

Compose requires database/staff/Grafana passwords from the environment and runs the app as a non-root user. PostgreSQL and the management port are not published by Compose; Prometheus/Grafana bind to localhost. Standalone server binding, HTTPS termination, backup encryption, brute-force login throttling, malware scanning, and a password-reset flow require additional infrastructure/features if needed beyond this lab scope.
