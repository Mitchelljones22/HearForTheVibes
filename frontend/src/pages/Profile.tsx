import { Link } from 'react-router-dom';
import DeleteAccountSection from '../components/profile/DeleteAccountSection';
import PageLoadStatus from '../components/profile/PageLoadStatus';
import PersonalInfoSection from '../components/profile/PersonalInfoSection';
import SecuritySection from '../components/profile/SecuritySection';
import { useLinkedBanks, useProfile } from '../hooks/useAccountData';
import { formatDate } from '../lib/dates';
import type { UserProfile } from '../types/profile';

function SummaryCard({ profile, bankCount }: { profile: UserProfile; bankCount: number | null }) {
  const initials = `${profile.firstName[0] ?? ''}${profile.lastName[0] ?? ''}`.toUpperCase();
  return (
    <section aria-label="Account summary" className="rounded-xl bg-white dark:bg-slate-900 p-6 shadow-sm ring-1 ring-slate-200 dark:ring-slate-800">
      <div className="flex flex-col items-center text-center">
        <div className="flex h-20 w-20 items-center justify-center rounded-full bg-indigo-100 dark:bg-indigo-500/20 text-2xl font-semibold text-indigo-700 dark:text-indigo-300"
             aria-hidden="true">
          {initials}
        </div>
        <p className="mt-4 text-lg font-semibold text-slate-900 dark:text-slate-100">{profile.firstName} {profile.lastName}</p>
        <p className="break-all text-sm text-slate-500 dark:text-slate-400">{profile.email}</p>
      </div>

      <dl className="mt-6 space-y-3 border-t border-slate-200 dark:border-slate-800 pt-5 text-sm">
        <div className="flex justify-between gap-3">
          <dt className="text-slate-500 dark:text-slate-400">Member since</dt>
          <dd className="font-medium text-slate-900 dark:text-slate-100">{profile.memberSince ? formatDate(profile.memberSince) : '—'}</dd>
        </div>
        <div className="flex justify-between gap-3">
          <dt className="text-slate-500 dark:text-slate-400">Linked banks</dt>
          <dd>
            <Link to="/settings" className="font-medium text-indigo-600 dark:text-indigo-400 hover:text-indigo-700 dark:hover:text-indigo-300">
              {bankCount ?? '—'}<span className="sr-only"> (manage in Settings)</span>
            </Link>
          </dd>
        </div>
        <div className="flex items-center justify-between gap-3">
          <dt className="text-slate-500 dark:text-slate-400">Two-factor</dt>
          <dd>
            <span className="inline-flex items-center rounded-full bg-slate-100 dark:bg-slate-800 px-2.5 py-1 text-xs font-semibold text-slate-600 dark:text-slate-400">
              Coming soon
            </span>
          </dd>
        </div>
      </dl>
    </section>
  );
}

export default function Profile() {
  const { state, setProfile, retry } = useProfile();
  // Only the count is shown here; banks are managed on the Settings page.
  const { banks } = useLinkedBanks();

  return (
    <div className="mx-auto max-w-6xl">
      <div className="mt-2">
        <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-slate-100">Profile</h1>
        <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">Manage your personal details and account security.</p>
      </div>

      <PageLoadStatus state={state} what="profile" onRetry={retry} />

      {state.status === 'ready' && (
        <div className="mt-6 grid items-start gap-5 lg:grid-cols-3">
          <div className="lg:sticky lg:top-6">
            <SummaryCard profile={state.profile} bankCount={banks?.length ?? null} />
          </div>
          <div className="space-y-5 lg:col-span-2">
            <PersonalInfoSection profile={state.profile} onUpdated={setProfile} />
            <SecuritySection profile={state.profile} onUpdated={setProfile} />
            <DeleteAccountSection />
          </div>
        </div>
      )}
    </div>
  );
}
