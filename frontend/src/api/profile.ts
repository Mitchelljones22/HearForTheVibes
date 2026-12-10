import { daysFromToday } from '../lib/dates';
import type { CurrentUser } from '../types/subscription';
import type { NotificationPreferences, PersonalInfo, UserProfile } from '../types/profile';

// The only place the profile page gets or saves account data.
//
// PLACEHOLDER: except changePassword, the backend endpoints don't exist yet, so
// the other functions below work on an in-memory copy of sample data (edits last
// until the page is reloaded). To hook up the backend, replace each function body
// with the fetch shown in its comment; the page doesn't need to change.
//
// Backend contract:
//   GET    /api/profile                 -> UserProfile for the logged-in user
//   PUT    /api/profile                 body PersonalInfo -> updated UserProfile
//                                       400/409 { errors: { fieldName: "message" } }
//   POST   /api/profile/password        (built) body { currentPassword, newPassword } -> 204
//                                       400 { errors: { currentPassword | newPassword: "..." } }
//                                       401 not logged in, or signed out after 5 wrong tries
//   PUT    /api/profile/notifications   body NotificationPreferences -> updated UserProfile
//   PUT    /api/profile/two-factor      body { enabled } -> updated UserProfile
//   DELETE /api/profile                 -> 204, ends the session

/** Thrown when the backend rejects a form, with a message per field. */
export class ProfileError extends Error {
  readonly errors: Record<string, string>;
  constructor(errors: Record<string, string>) {
    super(Object.values(errors)[0] ?? 'Request failed.');
    this.errors = errors;
  }
}

let placeholder: UserProfile | null = null;

// Sample data built around whoever is logged in, so the name and email match the header.
function sampleProfile(user: CurrentUser): UserProfile {
  return {
    id: user.id,
    firstName: user.firstName,
    lastName: user.lastName,
    email: user.email,
    phone: '5551234567',
    memberSince: '2025-03-14',
    passwordLastChanged: daysFromToday(-42),
    twoFactorEnabled: false,
    notifications: {
      renewalReminders: true,
      reminderDaysBefore: 3,
      weeklySummary: true,
      priceChangeAlerts: true,
      unusualCharges: false,
    },
  };
}

// Short pause so loading and saving states are visible, like a real request.
const pause = () => new Promise((resolve) => setTimeout(resolve, 400));

function current(): UserProfile {
  if (!placeholder) throw new Error('Profile not loaded.');
  return placeholder;
}

// Backend: drop the `user` argument and use
//   const res = await fetch('/api/profile');
//   if (!res.ok) throw new Error(`Could not load your profile (${res.status}).`);
//   return res.json();
export async function getProfile(user: CurrentUser): Promise<UserProfile> {
  await pause();
  placeholder ??= sampleProfile(user);
  return placeholder;
}

// Backend: PUT /api/profile with the info as JSON; on 400/409 read
// `{ errors }` from the body and throw new ProfileError(errors).
export async function updatePersonalInfo(info: PersonalInfo): Promise<UserProfile> {
  await pause();
  placeholder = { ...current(), ...info };
  return placeholder;
}

/** The backend ended the session (too many wrong current passwords): sign in again. */
export class SessionEndedError extends Error {}

// Real backend (see ProfileController.java). On success this browser stays signed in
// and every other session for the account is signed out.
export async function changePassword(currentPassword: string, newPassword: string): Promise<UserProfile> {
  const res = await fetch('/api/profile/password', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ currentPassword, newPassword }),
  });
  if (res.status === 401) throw new SessionEndedError('Your session ended. Sign in again.');
  if (!res.ok) {
    const data = await res.json().catch(() => null);
    throw new ProfileError(data?.errors ?? { form: 'Your password could not be changed. Try again.' });
  }
  // The rest of the profile is still placeholder data, so only the date is updated here.
  placeholder = { ...current(), passwordLastChanged: daysFromToday(0) };
  return placeholder;
}

// Backend: PUT /api/profile/notifications with the preferences as JSON.
export async function updateNotifications(notifications: NotificationPreferences): Promise<UserProfile> {
  await pause();
  placeholder = { ...current(), notifications };
  return placeholder;
}

// Backend: PUT /api/profile/two-factor with { enabled }.
export async function setTwoFactor(enabled: boolean): Promise<UserProfile> {
  await pause();
  placeholder = { ...current(), twoFactorEnabled: enabled };
  return placeholder;
}
