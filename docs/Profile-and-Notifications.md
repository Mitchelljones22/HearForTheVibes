# Profile and Notifications

The signed-in user's account is split across two pages:

- **Profile** (`/profile`): who you are. Personal info, email, password and security, and deleting the account.
- **Settings** (`/settings`): how the app works for you. Appearance (light, dark or system theme), notification emails, and linked banks.

Both pages use the same profile endpoints below. The theme is not stored on the server: it is a per-device choice kept in the browser's `localStorage` under `theme` (see `frontend/src/theme/theme.ts`; `frontend/public/theme-init.js` applies it before the page draws, so there is no white flash). "System" removes the key and follows the device.

Every endpoint takes the user from the session cookie, never from the URL or request body, so nobody can read or change another person's profile. API responses carry `Cache-Control: no-store`.

## Profile

| Field | Source |
| --- | --- |
| Name, email, phone | `users` table |
| Member since | `users.created_at`. Accounts created before this column existed show "—" |
| Password last changed | `users.password_changed_at` |
| Two-factor | Not built yet, shown as "Coming soon" |

### `GET /api/profile`

`200` with the profile:

```json
{
  "id": 3, "firstName": "Jane", "lastName": "Doe", "email": "jane@example.com", "phone": "8165550123",
  "memberSince": "2026-12-10", "passwordLastChanged": "2026-12-10", "pendingEmail": null,
  "notifications": { "renewalReminders": true, "reminderDaysBefore": 3, "weeklySummary": false, "priceChangeAlerts": false }
}
```

`401` when not signed in.

### `PUT /api/profile`

Body: `{ "firstName", "lastName", "email", "phone", "currentPassword"? }`. Uses the same rules and clean-up as registration (names trimmed and at most 100 characters, email lowercased, phone reduced to 10 digits). Other fields in the body are ignored.

Name and phone are saved at once. A new email needs `currentPassword` and is only requested: see below.

| Status | Meaning |
| --- | --- |
| `200` | Saved; returns the profile. A requested email appears as `pendingEmail` |
| `400` | `{ "errors": { field } }`: invalid field, or missing or wrong `currentPassword` |
| `401` | Not signed in, or signed out after 5 wrong current passwords on this session |
| `409` | `{ "errors": { "email" or "phone" } }`: used by another account |
| `429` | More than 5 email change requests an hour, or two within 30 seconds |

## Changing the email

1. The user enters a new email and their current password on the profile page.
2. The new address gets a single-use link to `/confirm-email?token=...`, valid for 60 minutes. The current address gets a notice naming the new one.
3. Until the link is used, the account keeps its current email for sign-in and all emails. A newer request replaces the older link.
4. On `/confirm-email`, the user presses **Confirm new email**. The page doesn't confirm on load, so mail scanners that open links can't use the token. This works signed in or out.
5. The account switches to the new email, open password reset links are cancelled, and the old address gets an "email was changed" notice.

Tokens work like password reset tokens: 256 random bits, only the SHA-256 hash stored (`email_change_tokens`), used up in one atomic `UPDATE`.

### `POST /api/profile/email/confirm`

Body: `{ "token": "<43 characters>" }`.

| Status | Meaning |
| --- | --- |
| `200` | `{ "message", "email" }`: the account now uses the new email |
| `400` | `{ "errors": { "token" } }`: invalid, expired, used or replaced link |
| `409` | `{ "errors": { "email" } }`: another account started using that email meanwhile |
| `429` | More than 10 attempts in 15 minutes from one IP address |

## Deleting the account

On the Profile page, **Delete account** opens a form that asks for the password twice and a ticked "I understand this permanently deletes my account and can't be undone" box. The final button stays disabled until all three are filled in. On success the browser is signed out and sent to `/login`.

### `DELETE /api/profile`

Body: `{ "password", "confirmPassword", "confirmed": true }`. There is no user ID in the body: any `id` or `userId` sent is ignored, and the account is always the session's.

- `204`: deleted. The session ends, and any other session of the account stops working.
- `400` `{ errors: { password | confirmPassword | confirmed } }`: a field missing, the passwords don't match, the box isn't ticked, or the password is wrong. Wrong passwords count toward the same five-per-session limit as the other password forms.
- `401`: not signed in, or signed out after too many wrong passwords.
- `503` `{ errors: { form } }`: the database failed. Nothing was deleted.

What gets deleted, all in one transaction (`AccountDeletionService`), so a failure deletes nothing:

1. Linked banks: each access token is revoked at Plaid (`/item/remove`), then the user's `plaid_items` rows are deleted. A failed revoke is logged and the row is still deleted.
2. The user's `subscriptions`.
3. The `users` row. Its reset links, email change links, notification settings and sent-notification records go with it (`ON DELETE CASCADE`).

Once the deletion has committed, a plain-text "Your Subscription Tracker account was deleted" email thanking the user, with an "Account life: <created> - <deleted>" line, goes to the address the account had (`AccountDeletedNotifier`). No email is sent when the deletion is refused or rolled back. Locally it shows up in Mailpit at http://localhost:8025.

Every delete is filtered by the session's user ID, bound as a query parameter (Spring Data derived queries, no SQL built from strings), so no other account's data can be touched.

## Notifications

Settings live in `notification_preferences`, one row per user, created the first time the user changes one. Until then the defaults apply: renewal reminders on, 3 days before; weekly summary and price change alerts off.

| Setting | What it does |
| --- | --- |
| Renewal reminders (1, 3 or 7 days before) | An email and an in-app popup for each active subscription renewing inside the window |
| Weekly summary | A Monday email with the number of active subscriptions, the monthly total (yearly plans count as a twelfth), and renewals in the next 7 days |
| Price change alerts | The choice is saved; alerts aren't sent yet because no price history is stored |

### `PUT /api/profile/notifications`

Body: all four settings. `reminderDaysBefore` must be 1, 3 or 7. Returns the saved settings, or `400 { "errors": { field } }`.

### `GET /api/notifications`

The popups: active subscriptions renewing within the user's reminder window, soonest first. Empty when renewal reminders are off. Each item has an `id` that stays the same for one renewal. The browser remembers dismissed IDs (not personal data) in `localStorage`, so each renewal pops up once.

### Email schedule

| Job | When | Setting |
| --- | --- | --- |
| `RenewalReminderJob` | Daily at 8:00 | `app.notifications.reminder-cron` |
| `WeeklySummaryJob` | Mondays at 8:00 | `app.notifications.summary-cron` |

Times and "today" use `app.time-zone` (`APP_TIME_ZONE`, default `America/Chicago`), because renewal dates have no time zone and Docker runs in UTC.

Each email is recorded in `sent_notifications` before it is sent, so a reminder goes out once per renewal date and a summary once per week, even after a restart. If sending fails, the record is removed and the next run retries. A reminder missed on its exact day still goes out the next day while the renewal is inside the window. Records are deleted after 60 days.

Locally the emails land in Mailpit at [http://localhost:8025](http://localhost:8025).

### Demo: send the emails every minute

Adding a subscription doesn't send anything by itself; the jobs only run on their schedule. To demo them without waiting for 8:00, restart the backend with both schedules set to every minute (PowerShell: set `$env:REMINDER_CRON` and `$env:SUMMARY_CRON` instead):

```sh
REMINDER_CRON="0 * * * * *" SUMMARY_CRON="0 * * * * *" docker compose up -d backend
```

Or put the two lines in `.env`. Then, within a minute:

- **Renewal reminder:** an email for each active subscription renewing between today and *today + reminder days*. Each renewal is emailed once; add a new subscription (or pick a longer window) to send another.
- **Weekly summary:** sent to users with *Weekly summary* turned on, once per week. To send it again, remove this week's record: `delete from sent_notifications where type = 'WEEKLY_SUMMARY';`

Run `docker compose up -d backend` without the variables to go back to the normal schedule.
