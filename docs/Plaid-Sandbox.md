# Plaid Sandbox (bank linking)

Bank linking uses [Plaid](https://plaid.com) in **Sandbox** mode: fake banks and fake
transactions, free, no real accounts involved.

## Setup (each developer)

1. Create a free account at https://dashboard.plaid.com and open **Developers → Keys**.
2. Copy your `client_id` and the **Sandbox** secret.
3. Add them to your `.env` in the repo root (git-ignored; start from `.env.sample`). Never commit them.
   ```
   PLAID_CLIENT_ID=your-client-id
   PLAID_SECRET=your-sandbox-secret
   ```
   - Docker Compose reads `.env` and passes them to the backend.
   - Running the backend from IntelliJ/VS Code instead: add the same two variables to the run configuration.
   - `PLAID_ENV` defaults to `sandbox`; leave it unset.

Without the keys the app still starts; bank linking just says it isn't set up.

## Trying it

1. Sign in, open the Dashboard, and click **Link a bank account**.
2. In the Plaid popup, choose **Continue without phone number**, then search for
   **First Platypus Bank** (a non-OAuth test bank; big banks like Chase ignore test usernames).
3. Sign in with username `user_transactions_dynamic` and any non-blank password.
   This test user has recurring charges (Netflix and Spotify), so there's something to find.
   (`user_good` / `pass_good` also works, but has little recurring data.)
4. Under **Found on your bank**, click **Add** on a charge. The form opens pre-filled from the
   bank; check it and save. It moves into **Your subscriptions** and drops off the found list.
5. If you see "Your bank data is still loading", wait a minute and click **Try again**.

A found charge with the same name as one you already track is marked
"You may already track this one." To remove a bank, go to **Settings → Linked banks**
(you can also link banks from there). Deleting your account removes every linked bank
and revokes it at Plaid (see [Profile and Notifications](Profile-and-Notifications.md#deleting-the-account)).

### Richer test data (unverified)

`docs/plaid-sandbox-user.json` is a custom test bank with 6 months of charges for
Netflix, Spotify, GitHub, Figma, AWS, Adobe, Slack, Zoom, Hulu, Disney+, ChatGPT
and Notion, mixed with everyday purchases.

1. Plaid Dashboard → **Build → Sandbox** (Sandbox Studio) → **Users** tab.
2. Create a user (e.g. `hftv_demo`) and paste the JSON as its configuration.
3. Link a bank as usual: **First Platypus Bank**, username `hftv_demo`, any password.

Dates shift forward automatically so the newest charge lands on the day you link.
Plaid's docs don't say whether recurring-charge detection runs on custom users, so if
nothing shows up under Found on your bank, use `user_transactions_dynamic` instead.

## How it works

The `subscriptions` table is the app's one list of subscriptions. Plaid only
**suggests** charges; nothing from the bank is saved until the user clicks Add.

```
Plaid (live) → Found on your bank → [Add] → POST /api/subscriptions → subscriptions table → Dashboard, Analytics
                        manual "Add subscription" button ↗
```

### Plaid endpoints

| Endpoint | What it does |
| --- | --- |
| `POST /api/plaid/link-token` | Creates a one-time `link_token` so the browser can open Plaid Link |
| `POST /api/plaid/exchange` | Swaps the `public_token` from Link for an `access_token`, saved in `plaid_items` |
| `GET /api/plaid/banks` | The user's linked banks |
| `DELETE /api/plaid/banks/{id}` | Disconnects a bank (also revokes it at Plaid) |
| `GET /api/plaid/detected-subscriptions` | Active recurring charges from `/transactions/recurring/get`, minus loan/credit card payments, transfers, bank fees and income |

The `access_token` stays on the server; it is never sent to the browser or logged.

### Subscription endpoints

| Endpoint | What it does |
| --- | --- |
| `GET /api/subscriptions` | The user's subscriptions, soonest renewal first |
| `POST /api/subscriptions` | Adds one; `plaidStreamId` is set when it came from a bank, so the same charge can't be added twice (409) |
| `PATCH /api/subscriptions/{id}` | Changes status: `active`, `paused` or `cancelled` |

Every endpoint needs a logged-in session and only touches that user's data;
another user's subscription or bank returns 404.
