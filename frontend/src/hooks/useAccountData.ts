import { useCallback, useEffect, useState } from 'react';
import { getLinkedBanks } from '../api/plaid';
import { getProfile, SessionEndedError } from '../api/profile';
import { useAuth } from '../auth/useAuth';
import type { LinkedBank } from '../types/plaid';
import type { UserProfile } from '../types/profile';

// Data shared by the Profile and Settings pages.

export type ProfileLoadState =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'ready'; profile: UserProfile };

/** Loads the signed-in user's profile; signs out if the session has ended elsewhere. */
export function useProfile() {
  const { auth, signOut } = useAuth();
  const [state, setState] = useState<ProfileLoadState>({ status: 'loading' });
  const [reloadKey, setReloadKey] = useState(0);
  const signedIn = auth.status === 'signedIn';

  useEffect(() => {
    if (!signedIn) return;
    let ignore = false;
    getProfile()
      .then((profile) => { if (!ignore) setState({ status: 'ready', profile }); })
      .catch((err: unknown) => {
        if (ignore) return;
        // Signed out elsewhere (or the password changed on another device): back to sign in.
        if (err instanceof SessionEndedError) { void signOut(); return; }
        setState({ status: 'error', message: err instanceof Error ? err.message : 'Something went wrong.' });
      });
    return () => { ignore = true; };
  }, [signedIn, signOut, reloadKey]);

  const setProfile = useCallback((profile: UserProfile) => setState({ status: 'ready', profile }), []);
  const retry = useCallback(() => {
    setState({ status: 'loading' });
    setReloadKey((k) => k + 1);
  }, []);

  return { state, setProfile, retry };
}

/** Loads linked banks separately, so a Plaid problem doesn't hide the rest of the page. */
export function useLinkedBanks() {
  const [banks, setBanks] = useState<LinkedBank[] | null>(null);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let ignore = false;
    getLinkedBanks()
      .then((list) => { if (!ignore) { setBanks(list); setError(''); } })
      .catch((err: unknown) => {
        if (!ignore) setError(err instanceof Error ? err.message : 'Could not load linked banks.');
      });
    return () => { ignore = true; };
  }, [reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);
  return { banks, error, reload };
}
