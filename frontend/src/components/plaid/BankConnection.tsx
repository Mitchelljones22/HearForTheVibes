import { useCallback, useEffect, useState } from 'react';
import { getDetectedSubscriptions, getLinkedBanks, removeBank } from '../../api/plaid';
import { formatDate } from '../../lib/dates';
import { frequencyLabel, nextChargeDate, toDraft } from '../../lib/bankSubscriptions';
import { formatCurrency } from '../../lib/subscriptionStats';
import type { DetectedSubscription, LinkedBank } from '../../types/plaid';
import type { Subscription } from '../../types/subscription';
import type { SubscriptionDraft } from '../dashboard/AddSubscriptionDialog';
import LinkBankButton from './LinkBankButton';

type BankConnectionProps = {
  /** The user's saved subscriptions, so charges already added aren't suggested again. */
  subscriptions: Subscription[];
  /** Opens the Add subscription form pre-filled from a bank charge. */
  onAdd: (draft: SubscriptionDraft) => void;
  /** Changes whenever subscriptions are added, so the found list refreshes. */
  refreshKey: number;
  /** Called after a bank is linked or removed. */
  onChanged: () => void;
};

type Found =
  | { status: 'idle' }
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'ready'; charges: DetectedSubscription[] };

const actionClass =
  'rounded-md px-2 py-1 text-sm font-semibold transition-colors disabled:cursor-not-allowed disabled:opacity-50 focus-visible:outline-2 focus-visible:outline-offset-1 focus-visible:outline-indigo-600 dark:focus-visible:outline-indigo-400';

function bankName(bank: LinkedBank): string {
  return bank.institutionName ?? 'Your bank';
}

// Dashboard panel: linked banks (each removable), the Link button, and the
// recurring charges Plaid found that haven't been added as subscriptions yet.
export default function BankConnection({ subscriptions, onAdd, refreshKey, onChanged }: BankConnectionProps) {
  const [banks, setBanks] = useState<LinkedBank[] | null>(null);
  const [found, setFound] = useState<Found>({ status: 'idle' });
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [confirmingId, setConfirmingId] = useState<number | null>(null);
  const [removingId, setRemovingId] = useState<number | null>(null);

  useEffect(() => {
    let ignore = false;
    (async () => {
      let banksLoaded = false;
      try {
        const list = await getLinkedBanks();
        if (ignore) return;
        banksLoaded = true;
        setBanks(list);
        setError('');
        if (list.length === 0) {
          setFound({ status: 'idle' });
          return;
        }
        setFound({ status: 'loading' });
        const charges = await getDetectedSubscriptions();
        if (!ignore) setFound({ status: 'ready', charges });
      } catch (err) {
        if (ignore) return;
        const message = err instanceof Error ? err.message : 'Could not load bank data.';
        // A failure loading banks belongs to the bar; a failure finding charges, to the found list.
        if (banksLoaded) setFound({ status: 'error', message });
        else setError(message);
      }
    })();
    return () => { ignore = true; };
  }, [reloadKey, refreshKey]);

  const handleChanged = useCallback(() => {
    setReloadKey((k) => k + 1);
    onChanged();
  }, [onChanged]);

  async function handleRemove(bank: LinkedBank) {
    setRemovingId(bank.id);
    setError('');
    try {
      await removeBank(bank.id);
      setConfirmingId(null);
      handleChanged();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not remove that bank.');
    } finally {
      setRemovingId(null);
    }
  }

  const linked = banks !== null && banks.length > 0;
  const addedStreamIds = new Set(subscriptions.map((s) => s.plaidStreamId).filter(Boolean));
  const trackedNames = new Set(subscriptions.map((s) => s.serviceName.trim().toLowerCase()));
  const notYetAdded = found.status === 'ready'
    ? found.charges.filter((c) => !addedStreamIds.has(c.streamId))
    : [];

  return (
    <section aria-label="Bank connections" className="mt-6 rounded-xl bg-white dark:bg-slate-900 shadow-sm ring-1 ring-slate-200 dark:ring-slate-800">
      <div className="flex flex-col gap-3 px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
        <p className="text-sm text-slate-600 dark:text-slate-400">
          {linked ? 'Linked banks' : 'Link a bank account to find subscriptions you might be paying for.'}
        </p>
        {banks !== null && (
          <LinkBankButton label={linked ? 'Link another bank' : 'Link a bank account'} onLinked={handleChanged} />
        )}
      </div>

      {error && <p role="alert" className="px-5 pb-4 text-sm text-rose-700 dark:text-rose-300">{error}</p>}

      {linked && (
        <ul className="mx-5 divide-y divide-slate-100 dark:divide-slate-800 border-t border-slate-100 dark:border-slate-800">
          {banks.map((bank) => (
            <li key={bank.id} className="flex items-center justify-between gap-3 py-2">
              <span className="text-sm font-medium text-slate-900 dark:text-slate-100">{bankName(bank)}</span>
              {confirmingId === bank.id ? (
                <div className="flex items-center gap-1">
                  <span className="mr-1 text-sm text-slate-600 dark:text-slate-400">Remove {bankName(bank)}?</span>
                  <button type="button" onClick={() => handleRemove(bank)} disabled={removingId === bank.id}
                          className={`${actionClass} text-rose-700 dark:text-rose-300 hover:bg-rose-50 dark:hover:bg-rose-500/10`}>
                    {removingId === bank.id ? 'Removing…' : 'Yes, remove'}
                  </button>
                  <button type="button" onClick={() => setConfirmingId(null)} disabled={removingId === bank.id}
                          className={`${actionClass} text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800`}>
                    Keep
                  </button>
                </div>
              ) : (
                <button type="button" onClick={() => setConfirmingId(bank.id)}
                        aria-label={`Remove ${bankName(bank)}`}
                        className={`${actionClass} text-rose-700 dark:text-rose-300 hover:bg-rose-50 dark:hover:bg-rose-500/10`}>
                  Remove
                </button>
              )}
            </li>
          ))}
        </ul>
      )}

      {linked && (
        <div className="border-t border-slate-200 dark:border-slate-800 px-5 py-4">
          <h2 className="text-sm font-semibold text-slate-900 dark:text-slate-100">Found on your bank</h2>

          {found.status === 'loading' && (
            <p role="status" className="mt-2 text-sm text-slate-500 dark:text-slate-400">Looking for recurring charges…</p>
          )}

          {found.status === 'error' && (
            <div role="alert" className="mt-2 text-sm text-rose-700 dark:text-rose-300">
              <p>{found.message}</p>
              <button type="button" onClick={() => setReloadKey((k) => k + 1)}
                      className={`${actionClass} mt-1 -ml-2 text-indigo-700 dark:text-indigo-300 hover:bg-indigo-50 dark:hover:bg-indigo-500/15`}>
                Try again
              </button>
            </div>
          )}

          {found.status === 'ready' && notYetAdded.length === 0 && (
            <p className="mt-2 text-sm text-slate-500 dark:text-slate-400">
              {found.charges.length === 0
                ? 'No recurring charges found yet.'
                : 'Every recurring charge from your bank is already in your subscriptions.'}
            </p>
          )}

          {notYetAdded.length > 0 && (
            <ul className="mt-2 divide-y divide-slate-100 dark:divide-slate-800">
              {notYetAdded.map((charge) => (
                <li key={charge.streamId} className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1 py-2.5">
                  <div className="min-w-0">
                    <p className="text-sm font-medium text-slate-900 dark:text-slate-100">{charge.name}</p>
                    <p className="text-xs text-slate-500 dark:text-slate-400">
                      {formatCurrency(charge.lastAmount)} · {frequencyLabel(charge.frequency)} · next {formatDate(nextChargeDate(charge))}
                      {banks.length > 1 && charge.institutionName ? ` · ${charge.institutionName}` : ''}
                    </p>
                    {trackedNames.has(charge.name.trim().toLowerCase()) && (
                      <p className="text-xs font-medium text-amber-700 dark:text-amber-300">You may already track this one.</p>
                    )}
                  </div>
                  <button type="button" onClick={() => onAdd(toDraft(charge))}
                          aria-label={`Add ${charge.name}`}
                          className="rounded-lg bg-indigo-50 dark:bg-indigo-500/15 px-3 py-1.5 text-sm font-semibold text-indigo-700 dark:text-indigo-300 hover:bg-indigo-100 dark:hover:bg-indigo-500/20 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-indigo-600 dark:focus-visible:outline-indigo-400">
                    Add
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
    </section>
  );
}
