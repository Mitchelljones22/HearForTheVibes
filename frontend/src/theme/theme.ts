import { useSyncExternalStore } from 'react';

// The appearance choice from Settings. It is a per-device preference, so it lives in this
// browser's localStorage rather than the database, and it applies on the sign-in pages too.
// public/theme-init.js applies the same rules before the page first draws: keep them in step.
export type Theme = 'light' | 'dark' | 'system';

const STORAGE_KEY = 'theme';
const darkQuery = window.matchMedia('(prefers-color-scheme: dark)');
const listeners = new Set<() => void>();

function readStored(): Theme {
  try {
    const value = localStorage.getItem(STORAGE_KEY);
    return value === 'light' || value === 'dark' ? value : 'system';
  } catch {
    return 'system'; // Storage blocked (private mode etc.): follow the device.
  }
}

let current: Theme = readStored();

function apply() {
  const dark = current === 'dark' || (current === 'system' && darkQuery.matches);
  document.documentElement.classList.toggle('dark', dark);
}

export function setTheme(theme: Theme) {
  current = theme;
  try {
    if (theme === 'system') localStorage.removeItem(STORAGE_KEY);
    else localStorage.setItem(STORAGE_KEY, theme);
  } catch {
    // Not saved, but still applied for this visit.
  }
  apply();
  listeners.forEach((notify) => notify());
}

// Follow the device when it switches between light and dark, if the user chose "System".
darkQuery.addEventListener('change', () => { if (current === 'system') apply(); });

// Keep other open tabs in step when the choice changes in one of them.
window.addEventListener('storage', (event) => {
  if (event.key !== STORAGE_KEY && event.key !== null) return;
  current = readStored();
  apply();
  listeners.forEach((notify) => notify());
});

function subscribe(notify: () => void) {
  listeners.add(notify);
  return () => { listeners.delete(notify); };
}

export function useTheme(): [Theme, (theme: Theme) => void] {
  const theme = useSyncExternalStore(subscribe, () => current);
  return [theme, setTheme];
}
