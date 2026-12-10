// Forgotten-password flow. Backend contract (see PasswordResetController.java):
//   POST /api/auth/forgot-password  body { email }
//        200 always for a well-formed email, whether or not it has an account
//        400 { errors: { email } }   429 { errors: { form } }
//   POST /api/auth/reset-password   body { token, password }
//        200 password changed, every session for the account ended
//        400 { errors: { token } } bad link, or { errors: { password } } weak or unchanged
//        429 { errors: { form } }

/** Thrown when a request fails, with a message per field (or `form` for the whole form). */
export class PasswordResetError extends Error {
  readonly errors: Record<string, string>;
  /** The reset link is invalid, expired or already used: ask for a new one. */
  readonly invalidLink: boolean;

  constructor(errors: Record<string, string>) {
    super(Object.values(errors)[0] ?? 'Request failed.');
    this.errors = errors;
    this.invalidLink = 'token' in errors;
  }
}

const fallbackMessages: Record<number, string> = {
  429: 'Too many attempts. Please wait a few minutes and try again.',
};

async function post(url: string, body: unknown): Promise<void> {
  let res: Response;
  try {
    res = await fetch(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
  } catch {
    throw new PasswordResetError({ form: 'Could not reach the server.' });
  }
  if (res.ok) return;

  const data = await res.json().catch(() => null);
  throw new PasswordResetError(data?.errors ?? {
    form: fallbackMessages[res.status] ?? 'Something went wrong. Please try again.',
  });
}

/** Emails a reset link if the address has an account. Succeeds either way. */
export function requestPasswordReset(email: string): Promise<void> {
  return post('/api/auth/forgot-password', { email });
}

/** Sets a new password using the token from an emailed link. */
export function resetPassword(token: string, password: string): Promise<void> {
  return post('/api/auth/reset-password', { token, password });
}
