import type { BillingCycle } from './subscription';

// Shapes returned by the backend's /api/plaid endpoints.

export interface LinkedBank {
  id: number;
  institutionName: string | null;
  /** ISO timestamp. */
  linkedAt: string;
}

/** A recurring charge Plaid found in a linked bank. A suggestion, not a saved subscription. */
export interface DetectedSubscription {
  streamId: string;
  name: string;
  description: string;
  /** Most recent charge, in US dollars. */
  lastAmount: number;
  averageAmount: number;
  /** Plaid's frequency, e.g. MONTHLY, WEEKLY, ANNUALLY. */
  frequency: string | null;
  /** Set when the frequency maps onto the app's billing cycles. */
  billingCycle: BillingCycle | null;
  /** YYYY-MM-DD */
  lastChargeDate: string | null;
  /** YYYY-MM-DD */
  predictedNextDate: string | null;
  /** Plaid's category, e.g. ENTERTAINMENT, GENERAL_SERVICES. */
  category: string | null;
  institutionName: string | null;
}
