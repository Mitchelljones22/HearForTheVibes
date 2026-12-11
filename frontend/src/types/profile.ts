// Shapes for the profile page. They match the backend's /api/profile responses
// (ProfileResponse.java and NotificationSettings.java).

export interface NotificationPreferences {
  /** Email (and an in-app alert) before a subscription renews. */
  renewalReminders: boolean;
  /** How many days before a renewal the reminder goes out. */
  reminderDaysBefore: 1 | 3 | 7;
  /** Monday email with subscription totals and the week's renewals. */
  weeklySummary: boolean;
  /** Alert when a subscription's price goes up. */
  priceChangeAlerts: boolean;
}

export interface UserProfile {
  id: number;
  firstName: string;
  lastName: string;
  email: string;
  /** 10 digits, no formatting. */
  phone: string;
  /** ISO date (YYYY-MM-DD); null for accounts created before this was recorded. */
  memberSince: string | null;
  /** ISO date (YYYY-MM-DD); null for accounts created before this was recorded. */
  passwordLastChanged: string | null;
  /** A new email waiting for its confirmation link to be opened, or null. */
  pendingEmail: string | null;
  notifications: NotificationPreferences;
}

/** The fields the "Personal information" form can change. */
export type PersonalInfo = Pick<UserProfile, 'firstName' | 'lastName' | 'email' | 'phone'>;

/** A subscription renewing soon, shown as a popup. From GET /api/notifications. */
export interface UpcomingRenewal {
  /** Stays the same for one renewal, so a dismissed popup stays dismissed. */
  id: string;
  subscriptionId: number;
  serviceName: string;
  cost: number;
  billingCycle: 'monthly' | 'yearly';
  /** YYYY-MM-DD */
  renewalDate: string;
  daysUntil: number;
}
