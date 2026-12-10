import { useCallback, useEffect, useState } from 'react';
import { usePlaidLink, type PlaidLinkOnSuccess, type PlaidLinkOnExit } from 'react-plaid-link';
import { createLinkToken, exchangePublicToken } from '../../api/plaid';

type LinkBankButtonProps = {
  label?: string;
  /** Called after the bank is linked and saved on the backend. */
  onLinked: () => void;
};

// Clicking fetches a fresh link token from the backend, then opens the Plaid
// Link popup as soon as the Plaid script is ready. Tokens are single-use, so
// it's cleared after each attempt.
export default function LinkBankButton({ label = 'Link a bank account', onLinked }: LinkBankButtonProps) {
  const [linkToken, setLinkToken] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const onSuccess = useCallback<PlaidLinkOnSuccess>(async (publicToken, metadata) => {
    setBusy(true);
    try {
      if (!publicToken) throw new Error('Bank linking didn’t finish. Try again.');
      await exchangePublicToken(publicToken, metadata.institution?.name ?? null);
      onLinked();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not finish linking your bank.');
    } finally {
      setLinkToken(null);
      setBusy(false);
    }
  }, [onLinked]);

  const onExit = useCallback<PlaidLinkOnExit>((err) => {
    setLinkToken(null);
    setBusy(false);
    if (err) setError('Bank linking was interrupted. Try again.');
  }, []);

  const { open, ready } = usePlaidLink({ token: linkToken, onSuccess, onExit });

  useEffect(() => {
    if (linkToken && ready) open();
  }, [linkToken, ready, open]);

  async function start() {
    setBusy(true);
    setError('');
    try {
      setLinkToken(await createLinkToken());
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not start bank linking.');
      setBusy(false);
    }
  }

  return (
    <div>
      <button
        type="button"
        onClick={start}
        disabled={busy}
        className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-sm hover:bg-indigo-500 disabled:cursor-not-allowed disabled:opacity-60 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-indigo-600 dark:focus-visible:outline-indigo-400"
      >
        {busy ? 'Connecting…' : label}
      </button>
      {error && <p role="alert" className="mt-2 text-sm text-rose-700 dark:text-rose-300">{error}</p>}
    </div>
  );
}
