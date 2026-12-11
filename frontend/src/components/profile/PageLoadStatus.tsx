import type { ProfileLoadState } from '../../hooks/useAccountData';

// Loading message or error-with-retry for the Profile and Settings pages; nothing once loaded.
export default function PageLoadStatus({ state, what, onRetry }: {
  state: ProfileLoadState;
  what: string;
  onRetry: () => void;
}) {
  if (state.status === 'loading') {
    return <p role="status" className="mt-10 text-sm text-slate-500 dark:text-slate-400">Loading your {what}…</p>;
  }
  if (state.status === 'error') {
    return (
      <div role="alert" className="mt-8 rounded-xl bg-rose-50 dark:bg-rose-500/10 p-5 text-sm text-rose-800 dark:text-rose-200 ring-1 ring-rose-200 dark:ring-rose-500/30">
        <p>{state.message}</p>
        <button type="button" onClick={onRetry}
                className="mt-3 rounded-lg bg-white dark:bg-slate-900 px-3 py-1.5 font-semibold text-rose-800 dark:text-rose-200 ring-1 ring-rose-300 dark:ring-rose-500/40 hover:bg-rose-100 dark:hover:bg-rose-500/20">
          Try again
        </button>
      </div>
    );
  }
  return null;
}
