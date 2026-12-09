import { mapBackendResponse } from '@/hooks/use-path-plus-purchase';
import type { ApplePurchaseConfirmationResponse } from '@/lib/api';

/**
 * Covers mapBackendResponse — the one piece of client-side purchase logic where a mistake
 * would mean granting (or wrongly denying) PATH Plus access. It maps our own backend's
 * ApplePurchaseConfirmationService response onto expo-iap's PurchaseConfirmation union, which
 * createPurchaseFlow uses to decide whether to grant and finish a transaction.
 */
describe('mapBackendResponse', () => {
  it('maps an active entitlement to entitled', () => {
    const response: ApplePurchaseConfirmationResponse = {
      outcome: 'ENTITLED',
      entitlement: { active: true, status: 'ACTIVE', currentPeriodEnd: '2026-02-01T00:00:00Z', gracePeriodEnd: null },
      message: null,
    };

    expect(mapBackendResponse(response)).toEqual({ status: 'entitled', alreadyGranted: false });
  });

  it('maps an ownership conflict to ownership_conflict, never to entitled', () => {
    const response: ApplePurchaseConfirmationResponse = {
      outcome: 'OWNERSHIP_CONFLICT',
      entitlement: null,
      message: 'This purchase is not associated with your account. Please contact support.',
    };

    expect(mapBackendResponse(response)).toEqual({ status: 'ownership_conflict', alreadyGranted: true });
  });

  it('maps ENTITLED-but-not-active (e.g. a replayed revoked transaction) to invalid, never to entitled', () => {
    const response: ApplePurchaseConfirmationResponse = {
      outcome: 'ENTITLED',
      entitlement: { active: false, status: 'REVOKED', currentPeriodEnd: null, gracePeriodEnd: null },
      message: null,
    };

    const result = mapBackendResponse(response);
    expect(result.status).toBe('invalid');
    expect(result.status).not.toBe('entitled');
  });

  it('maps ENTITLED with a null entitlement defensively to invalid rather than granting access', () => {
    const response: ApplePurchaseConfirmationResponse = {
      outcome: 'ENTITLED',
      entitlement: null,
      message: null,
    };

    expect(mapBackendResponse(response).status).toBe('invalid');
  });
});
