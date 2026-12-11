import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { deleteAccount, ProfileError, SessionEndedError } from '../../api/profile';
import { useAuth } from '../../auth/useAuth';
import { TrashIcon } from '../icons';
import ProfileSection from './ProfileSection';
import { errorNote, focusRing, inputClass, labelClass, secondaryButton } from './formStyles';

type FieldName = 'password' | 'confirmPassword';
type FormErrors = Partial<Record<FieldName | 'confirmed' | 'form', string>>;
const emptyValues: Record<FieldName, string> = { password: '', confirmPassword: '' };

const dangerButton =
  'rounded-lg bg-rose-600 px-4 py-2 text-sm font-semibold text-white shadow-sm transition-colors ' +
  `hover:bg-rose-700 disabled:cursor-not-allowed disabled:opacity-60 ${focusRing}`;

// Deleting needs the password typed twice and the "can't be undone" box ticked. The backend
// checks all three again and only ever deletes the signed-in account (from the session).
export default function DeleteAccountSection() {
  const { signOut } = useAuth();
  const navigate = useNavigate();
  const [confirming, setConfirming] = useState(false);
  const [values, setValues] = useState(emptyValues);
  const [understood, setUnderstood] = useState(false);
  const [errors, setErrors] = useState<FormErrors>({});
  const [deleting, setDeleting] = useState(false);

  const passwordsMatch = values.password === values.confirmPassword;
  const ready = !!values.password && !!values.confirmPassword && passwordsMatch && understood;

  function reset(open: boolean) {
    setValues(emptyValues);
    setUnderstood(false);
    setErrors({});
    setConfirming(open);
  }

  function handleChange(name: FieldName, value: string) {
    const next = { ...values, [name]: value };
    setValues(next);
    setErrors((prev) => ({
      ...prev,
      form: undefined,
      [name]: undefined,
      confirmPassword: next.confirmPassword && next.confirmPassword !== next.password
        ? 'Passwords do not match.' : undefined,
    }));
  }

  async function handleSubmit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!ready || deleting) return;

    setDeleting(true);
    try {
      await deleteAccount(values.password, values.confirmPassword, understood);
    } catch (err) {
      setDeleting(false);
      if (err instanceof SessionEndedError) {
        // Not signed in, or signed out after too many wrong passwords.
        await signOut();
        return;
      }
      setErrors(err instanceof ProfileError ? err.errors : { form: 'Your account could not be deleted. Try again.' });
      setValues(emptyValues);
      return;
    }
    // The backend already ended the session; clear it here too and leave the signed-in pages.
    await signOut();
    navigate('/login', { replace: true });
  }

  function field(name: FieldName, label: string) {
    return (
      <div>
        <label htmlFor={`delete-${name}`} className={labelClass}>{label}</label>
        <input
          id={`delete-${name}`} type="password" autoComplete="current-password"
          value={values[name]}
          onChange={(e) => handleChange(name, e.target.value)}
          aria-invalid={!!errors[name]}
          aria-describedby={errors[name] ? `delete-${name}-error` : undefined}
          className={inputClass(!!errors[name])}
        />
        {errors[name] && (
          <p id={`delete-${name}-error`} role="alert" className="mt-1.5 text-sm text-red-600 dark:text-red-400">{errors[name]}</p>
        )}
      </div>
    );
  }

  return (
    <ProfileSection
      id="delete-account"
      title="Delete account"
      description="Permanently remove your account and all tracked subscriptions. This can't be undone."
      icon={<TrashIcon className="h-5 w-5" />}
      danger
    >
      {!confirming ? (
        <button type="button" onClick={() => reset(true)} className={dangerButton}>
          Delete account
        </button>
      ) : (
        <form onSubmit={handleSubmit} noValidate className="space-y-4">
          {errors.form && <p role="alert" className={errorNote}>{errors.form}</p>}
          <p className="text-sm text-slate-600 dark:text-slate-400">
            This deletes your profile, subscriptions, linked banks and notification settings, and signs you out.
            Enter your password twice to continue.
          </p>
          <div className="grid gap-4 sm:grid-cols-2">
            {field('password', 'Password')}
            {field('confirmPassword', 'Confirm password')}
          </div>
          <div>
            <label className="flex items-start gap-2.5 text-sm text-slate-800 dark:text-slate-200">
              <input
                type="checkbox" checked={understood}
                onChange={(e) => { setUnderstood(e.target.checked); setErrors((prev) => ({ ...prev, confirmed: undefined })); }}
                aria-invalid={!!errors.confirmed}
                className={`mt-0.5 h-4 w-4 rounded border-slate-300 text-rose-600 accent-rose-600 ${focusRing}`}
              />
              <span>I understand this permanently deletes my account and can't be undone.</span>
            </label>
            {errors.confirmed && (
              <p role="alert" className="mt-1.5 text-sm text-red-600 dark:text-red-400">{errors.confirmed}</p>
            )}
          </div>
          <div className="flex justify-end gap-2 pt-1">
            <button type="button" onClick={() => reset(false)} disabled={deleting} className={secondaryButton}>
              Cancel
            </button>
            <button type="submit" disabled={!ready || deleting} className={dangerButton}>
              {deleting ? 'Deleting…' : 'Permanently delete account'}
            </button>
          </div>
        </form>
      )}
    </ProfileSection>
  );
}
