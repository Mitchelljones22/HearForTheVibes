# Password Reset and Password Change

Users can set a new password in two ways:

- **Forgot password** (signed out): `/forgotpassword` emails a single-use link to `/resetpassword?token=...`. The link expires after 15 minutes.
- **Change password** (signed in): the profile page's *Password & security* section asks for the current password. If the user doesn't remember it, *Email me a reset link* sends the same link as the forgot-password page.

Both ways reject the current password, enforce the registration password rules (`@StrongPassword`), sign out every other session, cancel any open reset links, and email the owner a "password changed" notice.

## Email in local development

Emails go to [Mailpit](https://mailpit.axllent.org/), a container that catches every message instead of delivering it. With the stack running, open [http://localhost:8025](http://localhost:8025) to read them. Clicking the reset link there opens the app's reset page.

| Setting | Compose value | Purpose |
| --- | --- | --- |
| `MAIL_HOST` / `MAIL_PORT` | `mailpit` / `1025` | SMTP server |
| `MAIL_FROM` | `Subscription Tracker <no-reply@subscriptiontracker.local>` (default) | Sender address |
| `APP_BASE_URL` | `http://localhost:5173` | Start of every emailed link |

When the backend runs on the host, the defaults in `application.properties` point to Mailpit on `localhost:1025`. Mailpit is for development only: links in it work, so never point a real deployment at it.

## Endpoints

### `POST /api/auth/forgot-password`

Body: `{"email":"jane@example.com"}`. The email is trimmed and lowercased, like at registration.

| Status | Meaning | Body |
| --- | --- | --- |
| `200 OK` | Request accepted. Returned whether or not the email has an account | `{"message":"If an account uses that email, a reset link is on its way."}` |
| `400 Bad Request` | Invalid email | `{"errors":{"email":"..."}}` |
| `429 Too Many Requests` | Rate limited | `{"errors":{"form":"..."}}` |

### `POST /api/auth/reset-password`

Body: `{"token":"<43 characters from the link>","password":"NewPassword1!"}`

| Status | Meaning | Body |
| --- | --- | --- |
| `200 OK` | Password changed, every session for the account ended | `{"message":"Your password has been reset."}` |
| `400 Bad Request` | Link invalid, expired, used or cancelled (any malformed token gets the same answer) | `{"errors":{"token":"..."}}` |
| `400 Bad Request` | New password breaks a rule, or is the current password | `{"errors":{"password":"..."}}` |
| `429 Too Many Requests` | Rate limited | `{"errors":{"form":"..."}}` |

When the password is rejected, the link is not used up, so the user can try again.

### `POST /api/profile/password` (requires login)

Body: `{"currentPassword":"...","newPassword":"..."}`

| Status | Meaning | Body |
| --- | --- | --- |
| `204 No Content` | Changed. This session stays signed in under a new session ID; every other session ends | none |
| `400 Bad Request` | Wrong current password | `{"errors":{"currentPassword":"Current password is incorrect."}}` |
| `400 Bad Request` | New password breaks a rule, or is the current password | `{"errors":{"newPassword":"..."}}` |
| `401 Unauthorized` | Not logged in, or the 5th wrong current password on this session, which signs it out | none, or `{"errors":{"form":"..."}}` |

All three endpoints return `503` with a `form` message when the database is unavailable.

## Code walkthrough

Most classes are in the `password` package. `SessionUser` and `SessionValidationInterceptor` are in `auth`, `ProfileController` is in `profile`, `AccountMailer` is in `mail`, and `RateLimiter` is in `common`.

| Class | Responsibility |
| --- | --- |
| `PasswordResetController`, `ProfileController` | HTTP only: validation, rate limits, status codes, session updates |
| `ResetLinkSender` | Handles forgot-password requests in the background (`@Async`) |
| `PasswordResetService` | Creates tokens and uses them to reset the password |
| `PasswordChangeService` | Checks the current password for a profile change |
| `PasswordUpdater` | Shared by both flows: rejects the current password, saves the new hash, cancels open links, publishes `PasswordChangedEvent` |
| `PasswordChangedNotifier` | Sends the "password changed" email after the transaction commits |
| `AccountMailer` | Writes and sends the plain-text emails |
| `ResetTokens` | Generates tokens and their SHA-256 hashes |
| `PasswordResetToken`, `PasswordResetTokenRepository` | The `password_reset_tokens` table |
| `SessionUser`, `SessionValidationInterceptor` | What a session stores, and ending sessions after a password change |
| `RateLimiter`, `AuthRateLimits` | In-memory request limits |
| `PasswordResetTokenCleanup` | Hourly job that deletes tokens a day after they expire |

On the frontend, `src/api/passwordReset.ts` calls the reset endpoints, `changePassword` in `src/api/profile.ts` calls the profile endpoint, and `components/profile/EmailResetLink.tsx` is the profile page's reset-link button.

## Security design

**SQL injection.** All database access goes through Spring Data repository methods, or JPQL queries with named `:parameters`. Request values are never joined into query text. Tokens must match `[A-Za-z0-9_-]{43}` and emails must be valid before any lookup runs.

**Token storage.** Tokens are 32 bytes from `SecureRandom` (256 bits), in URL-safe Base64. The table stores only their SHA-256 hash, so a database leak or backup doesn't contain working links. A fast hash is enough because the token is random, unlike a password.

**Single use, even under races.** One `UPDATE ... WHERE used_at IS NULL AND expires_at > now` marks a token used. Only the request that changes the row continues. A second request with the same link waits for the first to commit, then matches nothing. If the new password is then rejected, the transaction rolls back and the link still works.

**Link lifetime.** A link expires after 15 minutes. Asking for a new link, or changing the password in either way, cancels every open link. Tokens are deleted with their account (`ON DELETE CASCADE`).

**Account discovery.** Forgot-password returns the same response for every well-formed email. The lookup and email run in the background, so the response time doesn't depend on whether an account exists. Rate limits apply to the typed email whether or not it's registered, so a `429` reveals nothing either.

**Rate limits.**
- Forgot password: 10 per hour per IP, and 5 per hour per email with at least 60 seconds between requests.
- Reset password: 10 per 15 minutes per IP.
- Profile change: 5 wrong current passwords sign the session out. Signing back in needs the password, so a stolen session can't keep guessing.

Counts are kept in memory: they reset on restart and aren't shared between servers. A deployment with several servers would need shared storage, and behind a proxy it would need trusted forwarded-IP headers.

**Sessions.** Each session stores the account's `password_changed_at` from login. `SessionValidationInterceptor` compares it with the database on every API request and ends sessions that no longer match. That signs out stolen sessions as soon as the owner changes the password.

**Emails and links.** Emails are plain text, so user-entered names can't add HTML. Links always start with `APP_BASE_URL` and never with the request's `Host` header. The app sends `Referrer-Policy: no-referrer` (a meta tag in `index.html`), and the reset page removes the token from the address bar as soon as it loads.

**Logging.** Logs contain user IDs and, for rate limits, IP addresses. They never contain tokens, passwords, or the email typed for an address with no account. Exceptions while sending mail are logged by type only, because their messages can include addresses. Request records redact `toString`, and passwords and tokens are write-only in JSON.

**Input size.** Passwords are limited to 1024 characters before hashing. `@EmailAddress` checks the length (320 characters at most) before running its pattern, so a huge input can't make the pattern backtrack for a long time.

## Tests

`PasswordResetTests`, `ProfilePasswordTests` and `RateLimiterTests` cover:
- identical responses for known and unknown emails
- hash-only storage and the 15-minute lifetime
- single use, including two requests racing with one link
- expired, malformed, unknown and cancelled links
- rejecting the current password while the link stays usable
- the password rules
- ending other sessions, and keeping the current one under a new ID
- the wrong-password lockout
- the "password changed" email
- rate limits
- tokens and passwords never appearing in responses or logs

The mail sender is replaced with a Mockito mock in these tests, so they don't need Mailpit. Run them as described in the [README](../README.md#run-checks-inside-docker).
