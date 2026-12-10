import { useEffect, useId, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { createSubscription, SubscriptionFormError } from '../../api/subscriptions';
import { categories } from '../../lib/categories';
import type { BillingCycle, Subscription, SubscriptionCategory } from '../../types/subscription';

/** Values to pre-fill, e.g. from a charge Plaid found. Everything stays editable. */
export type SubscriptionDraft = {
  serviceName?: string;
  planTier?: string;
  category?: SubscriptionCategory;
  cost?: number;
  billingCycle?: BillingCycle;
  nextRenewalDate?: string;
  /** Kept out of the form; sent so the same bank charge can't be added twice. */
  plaidStreamId?: string | null;
};

type AddSubscriptionDialogProps = {
  /** Pre-filled values; omit for a blank manual entry. */
  draft?: SubscriptionDraft;
  onClose: () => void;
  onCreated: (subscription: Subscription) => void;
};

type FieldName = 'serviceName' | 'planTier' | 'category' | 'cost' | 'billingCycle' | 'nextRenewalDate';
type Values = Record<FieldName, string>;
type Errors = Partial<Record<FieldName | 'form', string>>;

function valuesFrom(draft?: SubscriptionDraft): Values {
  return {
    serviceName: draft?.serviceName ?? '',
    planTier: draft?.planTier ?? '',
    category: draft?.category ?? '',
    cost: draft?.cost !== undefined ? draft.cost.toFixed(2) : '',
    billingCycle: draft?.billingCycle ?? 'monthly',
    nextRenewalDate: draft?.nextRenewalDate ?? '',
  };
}

// Same rules as CreateSubscriptionRequest on the backend, so most mistakes are
// caught before sending. The backend still checks everything.
function validate(values: Values): Errors {
  const errors: Errors = {};
  if (!values.serviceName.trim()) errors.serviceName = 'Service name is required.';
  else if (values.serviceName.trim().length > 100) errors.serviceName = 'Service name must be 100 characters or fewer.';
  if (values.planTier.trim().length > 100) errors.planTier = 'Plan must be 100 characters or fewer.';
  if (!values.category) errors.category = 'Pick a category.';
  const cost = Number(values.cost);
  if (!values.cost.trim()) errors.cost = 'Cost is required.';
  else if (!Number.isFinite(cost) || cost <= 0) errors.cost = 'Cost must be more than $0.';
  else if (cost > 100_000) errors.cost = 'Cost must be $100,000 or less.';
  else if (!/^\d+(\.\d{1,2})?$/.test(values.cost.trim())) errors.cost = 'Cost can have at most 2 decimal places.';
  if (!/^\d{4}-\d{2}-\d{2}$/.test(values.nextRenewalDate)) errors.nextRenewalDate = 'Next renewal date is required.';
  return errors;
}

const labelClass = 'mb-1.5 block text-sm font-semibold text-slate-800 dark:text-slate-200';
const base =
  'w-full rounded-lg border px-3.5 py-2.5 text-sm text-slate-900 dark:text-slate-100 placeholder:text-slate-400 dark:placeholder:text-slate-500 focus:outline-none focus:ring-2';
const fieldClass = (hasError: boolean) =>
  hasError
    ? `${base} border-red-400 focus:border-red-500 focus:ring-red-500/30`
    : `${base} border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 focus:border-indigo-500 focus:ring-indigo-500/30`;

function ErrorText({ id, message }: { id: string; message?: string }) {
  if (!message) return null;
  return <p id={id} role="alert" className="mt-1.5 text-sm text-red-600 dark:text-red-400">{message}</p>;
}

// A modal form for adding one subscription. Render it only while it should be
// open; it opens when it appears, so every open starts from a fresh form.
// Uses the browser's <dialog>, which keeps keyboard focus inside and closes on Escape.
export default function AddSubscriptionDialog({ draft, onClose, onCreated }: AddSubscriptionDialogProps) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const [values, setValues] = useState<Values>(() => valuesFrom(draft));
  const [errors, setErrors] = useState<Errors>({});
  const [submitting, setSubmitting] = useState(false);
  const idPrefix = useId();
  const id = (name: string) => `${idPrefix}-${name}`;

  useEffect(() => {
    const dialog = dialogRef.current;
    if (dialog && !dialog.open) dialog.showModal();
  }, []);

  function update(name: FieldName, value: string) {
    setValues((v) => ({ ...v, [name]: value }));
    setErrors((e) => (e[name] ? { ...e, [name]: undefined } : e));
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    const found = validate(values);
    setErrors(found);
    if (Object.keys(found).length > 0) return;

    setSubmitting(true);
    try {
      const created = await createSubscription({
        serviceName: values.serviceName.trim(),
        planTier: values.planTier.trim(),
        category: values.category as SubscriptionCategory,
        cost: Number(values.cost),
        billingCycle: values.billingCycle as BillingCycle,
        nextRenewalDate: values.nextRenewalDate,
        plaidStreamId: draft?.plaidStreamId ?? null,
      });
      onCreated(created);
      onClose();
    } catch (err) {
      setErrors(err instanceof SubscriptionFormError
        ? err.errors
        : { form: 'Could not add the subscription. Try again.' });
    } finally {
      setSubmitting(false);
    }
  }

  const field = (name: FieldName) => ({
    id: id(name),
    name,
    value: values[name],
    'aria-invalid': !!errors[name],
    'aria-describedby': errors[name] ? id(`${name}-error`) : undefined,
    className: fieldClass(!!errors[name]),
  });

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={id('title')}
      onClose={onClose}
      className="m-auto w-[min(32rem,calc(100vw-2rem))] rounded-2xl bg-white dark:bg-slate-900 p-0 shadow-xl ring-1 ring-slate-900/10 dark:ring-white/10 backdrop:bg-slate-900/40 dark:backdrop:bg-black/60"
    >
      <form onSubmit={handleSubmit} noValidate aria-busy={submitting}>
        <div className="border-b border-slate-200 dark:border-slate-800 px-6 py-4">
          <h2 id={id('title')} className="text-lg font-semibold text-slate-900 dark:text-slate-100">Add subscription</h2>
          {draft?.plaidStreamId && (
            <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">Filled in from your bank. Check the details before saving.</p>
          )}
        </div>

        <fieldset disabled={submitting} className="space-y-4 px-6 py-5">
          {errors.form && (
            <p role="alert" className="rounded-lg bg-red-50 dark:bg-red-500/10 p-3 text-sm text-red-700 dark:text-red-300">{errors.form}</p>
          )}

          <div>
            <label htmlFor={id('serviceName')} className={labelClass}>Service</label>
            <input {...field('serviceName')} type="text" placeholder="e.g. Netflix" autoComplete="off" autoFocus
                   onChange={(e) => update('serviceName', e.target.value)} />
            <ErrorText id={id('serviceName-error')} message={errors.serviceName} />
          </div>

          <div>
            <label htmlFor={id('planTier')} className={labelClass}>
              Plan <span className="font-normal text-slate-500 dark:text-slate-400">(optional)</span>
            </label>
            <input {...field('planTier')} type="text" placeholder="e.g. Standard" autoComplete="off"
                   onChange={(e) => update('planTier', e.target.value)} />
            <ErrorText id={id('planTier-error')} message={errors.planTier} />
          </div>

          <div>
            <label htmlFor={id('category')} className={labelClass}>Category</label>
            <select {...field('category')} onChange={(e) => update('category', e.target.value)}>
              <option value="" disabled>Pick a category</option>
              {Object.entries(categories).map(([value, { label }]) => (
                <option key={value} value={value}>{label}</option>
              ))}
            </select>
            <ErrorText id={id('category-error')} message={errors.category} />
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor={id('cost')} className={labelClass}>Cost (USD)</label>
              <input {...field('cost')} type="number" inputMode="decimal" min="0.01" step="0.01" placeholder="0.00"
                     onChange={(e) => update('cost', e.target.value)} />
              <ErrorText id={id('cost-error')} message={errors.cost} />
            </div>
            <div>
              <label htmlFor={id('billingCycle')} className={labelClass}>Billed</label>
              <select {...field('billingCycle')} onChange={(e) => update('billingCycle', e.target.value)}>
                <option value="monthly">Monthly</option>
                <option value="yearly">Yearly</option>
              </select>
              <ErrorText id={id('billingCycle-error')} message={errors.billingCycle} />
            </div>
          </div>

          <div>
            <label htmlFor={id('nextRenewalDate')} className={labelClass}>Next renewal date</label>
            <input {...field('nextRenewalDate')} type="date"
                   onChange={(e) => update('nextRenewalDate', e.target.value)} />
            <ErrorText id={id('nextRenewalDate-error')} message={errors.nextRenewalDate} />
          </div>
        </fieldset>

        <div className="flex justify-end gap-2 border-t border-slate-200 dark:border-slate-800 px-6 py-4">
          <button type="button" onClick={onClose} disabled={submitting}
                  className="rounded-lg px-4 py-2 text-sm font-semibold text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-indigo-600 dark:focus-visible:outline-indigo-400">
            Cancel
          </button>
          <button type="submit" disabled={submitting}
                  className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-sm hover:bg-indigo-500 disabled:cursor-wait disabled:opacity-60 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-indigo-600 dark:focus-visible:outline-indigo-400">
            {submitting ? 'Adding…' : 'Add subscription'}
          </button>
        </div>
      </form>
    </dialog>
  );
}
