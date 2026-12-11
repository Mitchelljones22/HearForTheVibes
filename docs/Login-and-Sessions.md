# Login and Sessions

Signing in uses a server-side session. The browser only holds a random session ID in a cookie (`JSESSIONID`). The signed-in user's ID lives on the server, in the session. Spring Security's login filters are not used, only its password encoder (see [Registration](Registration.md)).

## Endpoints

### `POST /api/auth/login`

Body: `{"email":"jane@example.com","password":"..."}`. The email is trimmed and lowercased, like at registration. The password can be at most 1024 characters.

| Status | Meaning | Body |
| --- | --- | --- |
| `200 OK` | Signed in; a new session cookie is set | The user (`UserResponse`), never the password hash |
| `400 Bad Request` | Email or password missing | `{"errors":{"email":"..."}}` |
| `400 Bad Request` | Missing or malformed JSON | `{"errors":{"form":"Send a valid sign-in request."}}` |
| `401 Unauthorized` | Wrong email or password (same answer for both) | `{"errors":{"form":"Incorrect email or password."}}` |
| `503 Service Unavailable` | Database failed | `{"errors":{"form":"Sign in is temporarily unavailable. Try again."}}` |

### `GET /api/auth/me`

`200` with the signed-in user, or `401` when nobody is signed in. If the account was deleted while the session was open, the session ends and the answer is `401`.

### `POST /api/auth/logout`

Ends the session. Always `204 No Content`, even with no session.

## Session cookie

Set in `application.properties`:

| Setting | Value | Why |
| --- | --- | --- |
| `server.servlet.session.cookie.http-only` | `true` | JavaScript can't read the cookie |
| `server.servlet.session.cookie.same-site` | `lax` | Other websites can't send it along with requests they trigger |
| `server.servlet.session.timeout` | `30m` | Idle sessions end after 30 minutes |

Sessions are kept in the backend's memory, so restarting the backend signs everyone out.

## Code walkthrough

| Class | Responsibility |
| --- | --- |
| `SessionController` | The three endpoints above |
| `LoginService` | Checks the email and password. When the email doesn't exist it still checks a dummy hash, so a failed login takes the same time either way and can't reveal which emails are registered |
| `LoginRequest` | Request body. The password is write-only in JSON and `toString` is redacted |
| `SessionUser` | The one place that knows what a session holds: the user ID and the `password_changed_at` time from login. Also counts wrong current-password entries (see [Password Reset](Password-Reset.md)) |
| `SessionValidationInterceptor` | Runs before every `/api/**` request and ends the session if the user was deleted or changed their password since signing in |

Other controllers get the signed-in user with `SessionUser.id(request)` and answer `401` when it is `null`. Never take a user ID from the URL or request body.

**Session fixation.** Login throws away any existing session and starts a new one, so a session ID planted before login can't be reused after it.

## Frontend

| File | Responsibility |
| --- | --- |
| `src/auth/AuthProvider.tsx` | Asks `/api/auth/me` on page load, so a refresh keeps you signed in. Exposes `signIn`, `signOut` and `refreshUser` |
| `src/auth/ProtectedRoute.tsx` | Wraps the signed-in pages (Dashboard, Analytics, Profile, Settings). Signed-out visitors go to `/login` |
| `src/pages/Login.tsx` | The login form. After signing in it returns the user to the page they wanted, or `/dashboard` |

Any unknown address redirects to `/login` (see `App.tsx`).

## Tests

`SessionTests` covers:
- correct login, with no password hash in the response
- email matching regardless of case or spaces
- identical responses for a wrong password and an unknown email
- case-sensitive passwords
- login replacing an existing session
- `/me` signed in, signed out, and after the account was deleted
- logout, with and without a session
- missing fields
- malformed requests never exposing or logging the password

## Known gaps

- Login has no rate limit yet. Forgot-password and reset-password use `RateLimiter`, and login could reuse `AuthRateLimits` the same way.
- Two-factor sign-in is not built (the Profile page shows "Coming soon").
