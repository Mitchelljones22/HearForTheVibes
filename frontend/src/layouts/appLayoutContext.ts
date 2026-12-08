import { useOutletContext } from 'react-router-dom';
import type { SubscriptionDraft } from '../components/dashboard/AddSubscriptionDialog';

// What AppLayout shares with the signed-in pages it renders.
export type AppLayoutContext = {
  /** Opens the Add subscription form, optionally pre-filled (e.g. from a bank charge). */
  openAddForm: (draft?: SubscriptionDraft) => void;
  /** Goes up by one each time a subscription is added; pages reload their data when it changes. */
  subscriptionsVersion: number;
};

export function useAppLayout(): AppLayoutContext {
  return useOutletContext<AppLayoutContext>();
}
