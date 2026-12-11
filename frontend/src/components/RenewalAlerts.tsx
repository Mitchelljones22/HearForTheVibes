import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { getUpcomingRenewals } from '../api/profile';
import { formatShortDate } from '../lib/dates';
import type { UpcomingRenewal } from '../types/profile';
import { BellIcon, CloseIcon } from './icons';

// Popups for subscriptions renewing soon, from GET /api/notifications. The backend
// only returns them when renewal reminders are on, inside the user's chosen window.
// Dismissed popups are remembered in this browser by their ID (no personal data),
// so each renewal pops up once.

const MAX_SHOWN = 3;
const money = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' });

function storageKey(userId: number) {
  return `renewal-alerts-dismissed:${userId}`;
}

function readDismissed(userId: number): string[] {
  try {
    const value = JSON.parse(localStorage.getItem(storageKey(userId)) ?? '[]');
    return Array.isArray(value) ? value.filter((id): id is string => typeof id === 'string') : [];
  } catch {
    return [];
  }
}

function whenText(daysUntil: number, date: string): string {
  if (daysUntil <= 0) return 'today';
  if (daysUntil === 1) return 'tomorrow';
  return `in ${daysUntil} days (${formatShortDate(date)})`;
}

type Props = {
  userId: number;
  /** Changes when subscriptions are added, so the list reloads. */
  reloadKey: number;
};

export default function RenewalAlerts({ userId, reloadKey }: Props) {
  const [alerts, setAlerts] = useState<UpcomingRenewal[]>([]);
  const [dismissed, setDismissed] = useState<string[]>(() => readDismissed(userId));

  useEffect(() => {
    let ignore = false;
    getUpcomingRenewals()
      .then((list) => {
        if (ignore) return;
        setAlerts(list);
        // Forget dismissals for renewals that have passed, so storage doesn't grow.
        const current = new Set(list.map((a) => a.id));
        setDismissed((prev) => {
          const kept = prev.filter((id) => current.has(id));
          localStorage.setItem(storageKey(userId), JSON.stringify(kept));
          return kept;
        });
      })
      // Popups are extras: if they can't load, the page still works.
      .catch(() => { if (!ignore) setAlerts([]); });
    return () => { ignore = true; };
  }, [userId, reloadKey]);

  function dismiss(id: string) {
    setDismissed((prev) => {
      const next = [...prev, id];
      localStorage.setItem(storageKey(userId), JSON.stringify(next));
      return next;
    });
  }

  const visible = alerts.filter((a) => !dismissed.includes(a.id));
  if (visible.length === 0) return null;
  const hidden = visible.length - MAX_SHOWN;

  return (
    <section aria-label="Upcoming renewals"
             className="fixed right-4 top-20 z-40 flex w-[min(22rem,calc(100vw-2rem))] flex-col gap-2">
      {visible.slice(0, MAX_SHOWN).map((alert) => (
        <div key={alert.id} role="status"
             className="flex items-start gap-3 rounded-xl bg-white dark:bg-slate-900 p-4 shadow-lg ring-1 ring-slate-200 dark:ring-slate-800">
          <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-amber-50 dark:bg-amber-500/10 text-amber-700 dark:text-amber-300">
            <BellIcon className="h-4 w-4" />
          </div>
          <div className="min-w-0 flex-1 text-sm">
            <p className="font-semibold text-slate-900 dark:text-slate-100">
              <span className="break-words">{alert.serviceName}</span> renews {whenText(alert.daysUntil, alert.renewalDate)}
            </p>
            <p className="mt-0.5 text-slate-500 dark:text-slate-400">
              {money.format(alert.cost)} {alert.billingCycle === 'yearly' ? 'yearly' : 'monthly'} charge
            </p>
          </div>
          <button type="button" onClick={() => dismiss(alert.id)}
                  aria-label={`Dismiss the ${alert.serviceName} renewal alert`}
                  className="rounded-md p-1 text-slate-400 dark:text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800 hover:text-slate-600 dark:hover:text-slate-400">
            <CloseIcon className="h-4 w-4" />
          </button>
        </div>
      ))}
      {hidden > 0 && (
        <p className="rounded-lg bg-white dark:bg-slate-900 px-4 py-2 text-xs text-slate-500 dark:text-slate-400 shadow ring-1 ring-slate-200 dark:ring-slate-800">
          {hidden} more renewing soon.{' '}
          <Link to="/dashboard" className="font-semibold text-indigo-600 dark:text-indigo-400 hover:underline">See all</Link>
        </p>
      )}
    </section>
  );
}
