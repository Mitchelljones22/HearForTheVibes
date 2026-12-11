import type { NotificationPreferences, PersonalInfo, UpcomingRenewal, UserProfile } from '../types/profile';

// The only place the profile page gets or saves account data. The backend always
// works on the signed-in user (from the session cookie), never on an ID sent from here.
//
// Backend contract (ProfileController, EmailChangeController, NotificationController):
//   GET  /api/profile                  -> UserProfile
//   PUT  /api/profile                  body PersonalInfo & { currentPassword? } -> UserProfile
//        A new email needs currentPassword and only applies once its emailed link is
//        opened; until then it comes back as pendingEmail.
//        400/409/429 { errors: { fieldName | form: "message" } }
//   POST /api/profile/password         body { currentPassword, newPassword } -> 204
//   DELETE /api/profile                body { password, confirmPassword, confirmed: true } -> 204
//        Deletes the account and everything it owns, and ends the session.
//   POST /api/profile/email/confirm    body { token } -> { message, email }; 400 { errors: { token } }
//   PUT  /api/profile/notifications    body NotificationPreferences -> NotificationPreferences
//   GET  /api/notifications            -> UpcomingRenewal[]
//   401 from any of them (except confirm): not signed in, or signed out after 5 wrong passwords.

/** Thrown when the backend rejects a form, with a message per field. */
export class ProfileError extends Error {
  readonly errors: Record<string, string>;
  constructor(errors: Record<string, string>) {
    super(Object.values(errors)[0] ?? 'Request failed.');
    this.errors = errors;
  }
}

/** The backend ended the session (signed out, or too many wrong passwords): sign in again. */
export class SessionEndedError extends Error {}

async function send<T>(url: string, method: string, body: unknown, failure: string): Promise<T> {
  let res: Response;
  try {
    res = await fetch(url, {
      method,
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
  } catch {
    throw new ProfileError({ form: 'Could not reach the server.' });
  }
  if (res.status === 401) throw new SessionEndedError('Your session ended. Sign in again.');
  if (!res.ok) {
    const data = await res.json().catch(() => null);
    throw new ProfileError(data?.errors ?? { form: failure });
  }
  return res.status === 204 ? (undefined as T) : res.json();
}

export async function getProfile(): Promise<UserProfile> {
  const res = await fetch('/api/profile');
  if (res.status === 401) throw new SessionEndedError('Your session ended. Sign in again.');
  if (!res.ok) throw new Error(`Could not load your profile (${res.status}).`);
  return res.json();
}

/** `currentPassword` is only needed when the email changes. */
export function updatePersonalInfo(info: PersonalInfo, currentPassword?: string): Promise<UserProfile> {
  return send('/api/profile', 'PUT', { ...info, currentPassword },
    'Your changes could not be saved. Try again.');
}

/**
 * On success this browser stays signed in and every other session for the account is
 * signed out. Returns the reloaded profile, with the new "last changed" date.
 */
export async function changePassword(currentPassword: string, newPassword: string): Promise<UserProfile> {
  await send<void>('/api/profile/password', 'POST', { currentPassword, newPassword },
    'Your password could not be changed. Try again.');
  return getProfile();
}

/**
 * Permanently deletes the signed-in account. The backend checks both passwords match the
 * account and that `confirmed` is true, then ends the session.
 */
export function deleteAccount(password: string, confirmPassword: string, confirmed: boolean): Promise<void> {
  return send('/api/profile', 'DELETE', { password, confirmPassword, confirmed },
    'Your account could not be deleted. Try again.');
}

export function updateNotifications(notifications: NotificationPreferences): Promise<NotificationPreferences> {
  return send('/api/profile/notifications', 'PUT', notifications, 'That setting could not be saved. Try again.');
}

/** Applies an email change from the link sent to the new address. Works signed in or out. */
export async function confirmEmailChange(token: string): Promise<string> {
  const res = await fetch('/api/profile/email/confirm', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ token }),
  }).catch(() => null);
  if (!res) throw new ProfileError({ form: 'Could not reach the server.' });
  const data = await res.json().catch(() => null);
  if (!res.ok) throw new ProfileError(data?.errors ?? { form: 'Your email could not be changed. Try again.' });
  return data.email;
}

export async function getUpcomingRenewals(): Promise<UpcomingRenewal[]> {
  const res = await fetch('/api/notifications');
  if (!res.ok) throw new Error(`Could not load notifications (${res.status}).`);
  return res.json();
}
