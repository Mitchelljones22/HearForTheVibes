import type { SubscriptionDraft } from '../components/dashboard/AddSubscriptionDialog';
import type { DetectedSubscription } from '../types/plaid';
import type { SubscriptionCategory } from '../types/subscription';
import { parseIsoDate, toIsoDate } from './dates';

// Turns a recurring charge Plaid found into a pre-filled Add subscription form.
// Everything here is a best guess; the user can change any of it before saving.

// Known services first; Plaid's own category is only a rough fallback.
const knownServices: [RegExp, SubscriptionCategory][] = [
  [/netflix|spotify|hulu|disney|hbo|youtube|apple music|paramount|peacock|twitch|playstation|xbox|nintendo|steam|audible|crunchyroll|prime video/i, 'entertainment'],
  [/github|jetbrains|gitlab|vercel|netlify|heroku|openai|chatgpt|anthropic|claude|copilot|postman|docker/i, 'developer'],
  [/figma|adobe|photoshop|canva|sketch|creative cloud/i, 'design'],
  [/\baws\b|amazon web services|google cloud|azure|digitalocean|linode|cloudflare/i, 'cloud'],
  [/zoom|slack|discord|verizon|at&t|t-mobile|comcast|xfinity|spectrum/i, 'communication'],
  [/notion|dropbox|google one|google workspace|microsoft 365|office 365|evernote|todoist|1password|icloud/i, 'productivity'],
];

function categoryOf(sub: DetectedSubscription): SubscriptionCategory {
  const text = `${sub.name} ${sub.description}`;
  for (const [pattern, category] of knownServices) {
    if (pattern.test(text)) return category;
  }
  return sub.category === 'ENTERTAINMENT' ? 'entertainment' : 'other';
}

// The app only has monthly and yearly cycles, so shorter cycles are pre-filled
// as their monthly total (e.g. $10 weekly -> $43.33 monthly).
const chargesPerMonth: Record<string, number> = {
  WEEKLY: 52 / 12,
  BIWEEKLY: 26 / 12,
  SEMI_MONTHLY: 2,
};

const frequencyLabels: Record<string, string> = {
  WEEKLY: 'Weekly',
  BIWEEKLY: 'Every 2 weeks',
  SEMI_MONTHLY: 'Twice a month',
  MONTHLY: 'Monthly',
  ANNUALLY: 'Yearly',
};

export function frequencyLabel(frequency: string | null): string {
  return (frequency && frequencyLabels[frequency]) || 'Irregular';
}

/** Moves a date forward one billing period. */
function advance(date: Date, frequency: string | null): void {
  switch (frequency) {
    case 'WEEKLY': date.setDate(date.getDate() + 7); break;
    case 'BIWEEKLY': date.setDate(date.getDate() + 14); break;
    case 'SEMI_MONTHLY': date.setDate(date.getDate() + 15); break;
    case 'ANNUALLY': date.setFullYear(date.getFullYear() + 1); break;
    default: date.setMonth(date.getMonth() + 1);
  }
}

/** Plaid's predicted date, rolled forward if it's already passed (common with Sandbox data). */
export function nextChargeDate(sub: DetectedSubscription): string {
  const start = sub.predictedNextDate ?? sub.lastChargeDate;
  if (!start) return toIsoDate(new Date());

  const date = parseIsoDate(start);
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  for (let i = 0; date < today && i < 600; i++) advance(date, sub.frequency);
  return toIsoDate(date);
}

export function toDraft(sub: DetectedSubscription): SubscriptionDraft {
  const perMonth = sub.frequency ? chargesPerMonth[sub.frequency] : undefined;
  return {
    serviceName: sub.name,
    planTier: '',
    category: categoryOf(sub),
    cost: perMonth ? Math.round(sub.lastAmount * perMonth * 100) / 100 : sub.lastAmount,
    billingCycle: sub.billingCycle ?? 'monthly',
    nextRenewalDate: nextChargeDate(sub),
    plaidStreamId: sub.streamId,
  };
}
