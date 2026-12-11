import LinkedBanksSection from '../components/profile/LinkedBanksSection';
import NotificationsSection from '../components/profile/NotificationsSection';
import PageLoadStatus from '../components/profile/PageLoadStatus';
import AppearanceSection from '../components/settings/AppearanceSection';
import { useLinkedBanks, useProfile } from '../hooks/useAccountData';

// How the app works for you: appearance, notification emails and linked banks.
// Who you are (name, email, password, deleting the account) lives on the Profile page.
export default function Settings() {
  const { state, setProfile, retry } = useProfile();
  const { banks, error: bankError, reload: reloadBanks } = useLinkedBanks();

  return (
    <div className="mx-auto max-w-3xl">
      <div className="mt-2">
        <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-slate-100">Settings</h1>
        <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">Choose how the app looks, what it emails you, and which banks it reads.</p>
      </div>

      <div className="mt-6 space-y-5">
        {/* Appearance needs nothing from the server, so it shows even while the rest loads. */}
        <AppearanceSection />

        <PageLoadStatus state={state} what="settings" onRetry={retry} />
        {state.status === 'ready' && (
          <NotificationsSection profile={state.profile} onUpdated={setProfile} />
        )}

        <LinkedBanksSection banks={banks} loadError={bankError} onChanged={reloadBanks} />
      </div>
    </div>
  );
}
