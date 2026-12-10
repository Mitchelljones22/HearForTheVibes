import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { confirmEmailChange, ProfileError } from '../api/profile';
import { useAuth } from '../auth/useAuth';
import AuthLayout from '../components/AuthLayout';

const buttonClass =
  'mt-2 block w-full rounded-lg bg-indigo-600 px-4 py-2.5 text-center text-sm font-semibold text-white ' +
  'transition-colors hover:bg-indigo-700 focus:outline-none focus:ring-2 focus:ring-indigo-500 ' +
  'focus:ring-offset-2 disabled:opacity-60';

type State =
  | { status: 'ready' }
  | { status: 'saving' }
  | { status: 'done'; email: string }
  | { status: 'failed'; message: string; invalidLink: boolean };

// Opened from the link emailed to a new address: /confirm-email?token=...
// The change only happens when the button is pressed, not on page load, so a mail
// scanner that opens links on its own can't use up the link.
export default function ConfirmEmail() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const { auth, refreshUser } = useAuth();
  // Read the token once, then take it out of the address bar and browser history.
  const [token] = useState(() => searchParams.get('token'));
  useEffect(() => {
    if (searchParams.has('token')) navigate('/confirm-email', { replace: true });
  }, [searchParams, navigate]);
  const [state, setState] = useState<State>({ status: 'ready' });

  async function confirm() {
    setState({ status: 'saving' });
    try {
      const email = await confirmEmailChange(token ?? '');
      setState({ status: 'done', email });
      if (auth.status === 'signedIn') void refreshUser();
    } catch (err) {
      const errors = err instanceof ProfileError ? err.errors : {};
      setState({
        status: 'failed',
        message: Object.values(errors)[0] ?? 'Your email could not be changed. Try again.',
        invalidLink: 'token' in errors,
      });
    }
  }

  const next = auth.status === 'signedIn'
    ? <Link to="/profile" className={buttonClass}>Back to your profile</Link>
    : <Link to="/login" className={buttonClass}>Go to sign in</Link>;

  if (!token || (state.status === 'failed' && state.invalidLink)) {
    return (
      <AuthLayout title="Link expired or invalid" subtitle="This confirmation link can no longer be used">
        <div className="mt-7 space-y-4">
          <p role="alert" className="rounded-lg bg-red-50 dark:bg-red-500/10 px-3.5 py-2.5 text-sm text-red-700 dark:text-red-300 ring-1 ring-red-200 dark:ring-red-500/30">
            This link is invalid, has expired, or has already been used. Change your email again from
            your profile to get a new one.
          </p>
          {next}
        </div>
      </AuthLayout>
    );
  }

  if (state.status === 'done') {
    return (
      <AuthLayout title="Email changed" subtitle="Your account uses its new address">
        <div className="mt-7 space-y-4">
          <p role="status" className="rounded-lg bg-emerald-50 dark:bg-emerald-500/10 px-3.5 py-2.5 text-sm text-emerald-800 dark:text-emerald-200 ring-1 ring-emerald-200 dark:ring-emerald-500/30">
            Your account now uses {state.email}. Sign in with it from now on.
          </p>
          {next}
        </div>
      </AuthLayout>
    );
  }

  return (
    <AuthLayout title="Confirm your new email" subtitle="One more step to change your account's email">
      <div className="mt-7 space-y-4">
        {state.status === 'failed' && (
          <p role="alert" className="rounded-lg bg-red-50 dark:bg-red-500/10 px-3.5 py-2.5 text-sm text-red-700 dark:text-red-300 ring-1 ring-red-200 dark:ring-red-500/30">
            {state.message}
          </p>
        )}
        <p className="text-sm text-slate-600 dark:text-slate-400">
          Confirm to start using this address for sign-in and account emails.
        </p>
        <button type="button" onClick={confirm} disabled={state.status === 'saving'} className={buttonClass}>
          {state.status === 'saving' ? 'Confirming…' : 'Confirm new email'}
        </button>
      </div>
    </AuthLayout>
  );
}
