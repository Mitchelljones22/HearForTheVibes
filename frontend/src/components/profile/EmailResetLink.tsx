import { useState } from 'react';
import { requestPasswordReset } from '../../api/passwordReset';
import { focusRing } from './formStyles';

type Status =
  | { state: 'idle' }
  | { state: 'sending' }
  | { state: 'sent' }
  | { state: 'error'; message: string };

// For signed-in users who don't remember their current password: emails them the same
// reset link as the "Forgot password" page, to the address on their account.
export default function EmailResetLink({ email }: { email: string }) {
  const [status, setStatus] = useState<Status>({ state: 'idle' });

  async function handleClick() {
    setStatus({ state: 'sending' });
    try {
      await requestPasswordReset(email);
      setStatus({ state: 'sent' });
    } catch (err) {
      setStatus({ state: 'error', message: err instanceof Error ? err.message : 'The link could not be sent.' });
    }
  }

  if (status.state === 'sent') {
    return (
      <p role="status" className="mt-1.5 text-sm text-emerald-700 dark:text-emerald-300">
        We emailed a reset link to <span className="font-semibold">{email}</span>. It expires in 15 minutes.
      </p>
    );
  }

  return (
    <div className="mt-1.5 text-sm">
      <button type="button" onClick={handleClick} disabled={status.state === 'sending'}
        className={`rounded font-semibold text-indigo-600 dark:text-indigo-400 hover:text-indigo-700 dark:hover:text-indigo-300 hover:underline disabled:opacity-60 ${focusRing}`}>
        {status.state === 'sending' ? 'Sending reset link…' : 'Forgot your current password? Email me a reset link'}
      </button>
      {status.state === 'error' && (
        <p role="alert" className="mt-1 text-red-600 dark:text-red-400">{status.message}</p>
      )}
    </div>
  );
}
