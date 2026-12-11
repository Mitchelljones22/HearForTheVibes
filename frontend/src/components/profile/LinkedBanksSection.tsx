import { useState } from 'react';
import { removeBank } from '../../api/plaid';
import { formatDate } from '../../lib/dates';
import type { LinkedBank } from '../../types/plaid';
import { WalletIcon } from '../icons';
import LinkBankButton from '../plaid/LinkBankButton';
import ProfileSection from './ProfileSection';
import { errorNote, focusRing } from './formStyles';

type Props = {
  /** null while loading. */
  banks: LinkedBank[] | null;
  /** Set when the list couldn't be loaded. */
  loadError: string;
  /** Called after a bank is linked or removed, so the page reloads the list. */
  onChanged: () => void;
};

function bankName(bank: LinkedBank): string {
  return bank.institutionName ?? 'Your bank';
}

// The user's banks linked through Plaid (same data as the Dashboard's bank panel).
// Linking and removing go straight to the backend's /api/plaid endpoints.
export default function LinkedBanksSection({ banks, loadError, onChanged }: Props) {
  const [confirmingId, setConfirmingId] = useState<number | null>(null);
  const [removingId, setRemovingId] = useState<number | null>(null);
  const [error, setError] = useState('');

  async function handleRemove(bank: LinkedBank) {
    setRemovingId(bank.id);
    setError('');
    try {
      await removeBank(bank.id);
      setConfirmingId(null);
      onChanged();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not remove that bank.');
    } finally {
      setRemovingId(null);
    }
  }

  const linked = banks !== null && banks.length > 0;
  const action = banks !== null && (
    <LinkBankButton label={linked ? 'Link another bank' : 'Link a bank account'} onLinked={onChanged} />
  );
  const shownError = error || loadError;

  return (
    <ProfileSection
      id="linked-banks"
      title="Linked banks"
      description="Banks we check for recurring charges. Your bank login is never stored here."
      icon={<WalletIcon className="h-5 w-5" />}
      action={action}
    >
      {shownError && <p role="alert" className={`mb-3 ${errorNote}`}>{shownError}</p>}

      {banks === null && !loadError && (
        <p role="status" className="text-sm text-slate-500 dark:text-slate-400">Loading your banks…</p>
      )}

      {banks !== null && banks.length === 0 && (
        <p className="text-sm text-slate-500 dark:text-slate-400">No banks linked yet.</p>
      )}

      {linked && (
        <ul className="divide-y divide-slate-200 dark:divide-slate-800 rounded-lg ring-1 ring-slate-200 dark:ring-slate-800">
          {banks.map((bank) => (
            <li key={bank.id} className="flex flex-wrap items-center justify-between gap-3 p-4">
              <div>
                <p className="text-sm font-medium text-slate-900 dark:text-slate-100">{bankName(bank)}</p>
                <p className="text-sm text-slate-500 dark:text-slate-400">Linked {formatDate(bank.linkedAt.slice(0, 10))}</p>
              </div>
              {confirmingId === bank.id ? (
                <div className="flex items-center gap-1">
                  <span className="mr-1 text-sm text-slate-600 dark:text-slate-400">Remove {bankName(bank)}?</span>
                  <button type="button" onClick={() => handleRemove(bank)} disabled={removingId === bank.id}
                          className={`rounded-lg px-3 py-1.5 text-sm font-semibold text-rose-700 dark:text-rose-300 hover:bg-rose-50 dark:hover:bg-rose-500/10 disabled:opacity-50 ${focusRing}`}>
                    {removingId === bank.id ? 'Removing…' : 'Yes, remove'}
                  </button>
                  <button type="button" onClick={() => setConfirmingId(null)} disabled={removingId === bank.id}
                          className={`rounded-lg px-3 py-1.5 text-sm font-medium text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-50 ${focusRing}`}>
                    Keep
                  </button>
                </div>
              ) : (
                <button type="button" onClick={() => setConfirmingId(bank.id)}
                        aria-label={`Remove ${bankName(bank)}`}
                        className={`rounded-lg px-3 py-1.5 text-sm font-medium text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800 hover:text-slate-900 dark:hover:text-slate-100 ${focusRing}`}>
                  Remove
                </button>
              )}
            </li>
          ))}
        </ul>
      )}
    </ProfileSection>
  );
}
