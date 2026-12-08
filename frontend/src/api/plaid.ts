import type { DetectedSubscription, LinkedBank } from '../types/plaid';

// Bank linking through Plaid. Always talks to the real backend (Plaid Sandbox
// supplies the test data), even when VITE_USE_MOCKS=true.
//
// Backend contract:
//   POST /api/plaid/link-token              -> { linkToken }
//   POST /api/plaid/exchange                body { publicToken, institutionName } -> 201 LinkedBank
//   GET  /api/plaid/banks                   -> LinkedBank[]
//   DELETE /api/plaid/banks/{id}            -> 204
//   GET  /api/plaid/detected-subscriptions  -> DetectedSubscription[]
// Errors come back as { errors: { form: "message safe to show" } }.

export class PlaidRequestError extends Error {
  readonly status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

async function errorFrom(res: Response, fallback: string): Promise<PlaidRequestError> {
  if (res.status === 401) return new PlaidRequestError(401, 'Your session ended. Sign in again.');
  try {
    const body = await res.json();
    const message = body?.errors?.form;
    if (typeof message === 'string') return new PlaidRequestError(res.status, message);
  } catch {
    // Not JSON; use the fallback below.
  }
  return new PlaidRequestError(res.status, fallback);
}

export async function createLinkToken(): Promise<string> {
  const res = await fetch('/api/plaid/link-token', { method: 'POST' });
  if (!res.ok) throw await errorFrom(res, 'Could not start bank linking. Try again.');
  const body: { linkToken: string } = await res.json();
  return body.linkToken;
}

export async function exchangePublicToken(publicToken: string, institutionName: string | null): Promise<LinkedBank> {
  const res = await fetch('/api/plaid/exchange', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ publicToken, institutionName }),
  });
  if (!res.ok) throw await errorFrom(res, 'Could not finish linking your bank. Try again.');
  return res.json();
}

export async function getLinkedBanks(): Promise<LinkedBank[]> {
  const res = await fetch('/api/plaid/banks');
  if (!res.ok) throw await errorFrom(res, `Could not load linked banks (${res.status}).`);
  return res.json();
}

export async function removeBank(id: number): Promise<void> {
  const res = await fetch(`/api/plaid/banks/${id}`, { method: 'DELETE' });
  // 404 means it's already gone, which is what the user wanted.
  if (!res.ok && res.status !== 404) throw await errorFrom(res, 'Could not remove that bank. Try again.');
}

export async function getDetectedSubscriptions(): Promise<DetectedSubscription[]> {
  const res = await fetch('/api/plaid/detected-subscriptions');
  if (!res.ok) throw await errorFrom(res, `Could not load charges from your bank (${res.status}).`);
  return res.json();
}
