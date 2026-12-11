import type { ReactNode } from 'react';
import { APP_NAME } from '../../config';
import { useTheme, type Theme } from '../../theme/theme';
import { MonitorIcon, MoonIcon, SunIcon } from '../icons';
import ProfileSection from '../profile/ProfileSection';

const options: { value: Theme; label: string; hint: string; icon: ReactNode }[] = [
  { value: 'light', label: 'Light', hint: 'Always light', icon: <SunIcon className="h-5 w-5" /> },
  { value: 'dark', label: 'Dark', hint: 'Always dark', icon: <MoonIcon className="h-5 w-5" /> },
  { value: 'system', label: 'System', hint: "Match this device's setting", icon: <MonitorIcon className="h-5 w-5" /> },
];

// Light, dark or follow the device. Saved in this browser only, so each device can differ.
export default function AppearanceSection() {
  const [theme, setTheme] = useTheme();

  return (
    <ProfileSection
      id="appearance"
      title="Appearance"
      description={`Choose your ${APP_NAME} theme.`}
      icon={<SunIcon className="h-5 w-5" />}
    >
      <fieldset>
        <legend className="sr-only">Theme</legend>
        <div className="grid gap-3 sm:grid-cols-3">
          {options.map((option) => (
            <label key={option.value}
                   className="flex cursor-pointer items-center gap-3 rounded-lg p-3.5 ring-1 ring-slate-300 transition-colors hover:bg-slate-50 has-checked:bg-indigo-50 has-checked:ring-2 has-checked:ring-indigo-600 has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-indigo-600 dark:ring-slate-700 dark:hover:bg-slate-800 dark:has-checked:bg-indigo-500/15 dark:has-checked:ring-indigo-400">
              <input type="radio" name="theme" value={option.value} checked={theme === option.value}
                     onChange={() => setTheme(option.value)} className="sr-only" />
              <span className="text-indigo-600 dark:text-indigo-400">{option.icon}</span>
              <span>
                <span className="block text-sm font-semibold text-slate-900 dark:text-slate-100">{option.label}</span>
                <span className="block text-xs text-slate-500 dark:text-slate-400">{option.hint}</span>
              </span>
            </label>
          ))}
        </div>
      </fieldset>
    </ProfileSection>
  );
}
