import { useRouter } from 'expo-router';
import { SymbolView, type SymbolViewProps } from 'expo-symbols';
import { useEffect } from 'react';
import { ActivityIndicator, ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { OnboardingGuard } from '@/components/onboarding/onboarding-guard';
import { pathoraCardSurface } from '@/components/pathora-card-styles';
import { PathoraButton } from '@/components/pathora-button';
import { PathoraDetailHeader } from '@/components/pathora-detail-header';
import { PathoraInlineNotice } from '@/components/pathora-inline-notice';
import { PathoraColors, PathoraFonts, PathoraSpacing } from '@/constants/pathora-theme';
import { usePathPlusPurchase } from '@/hooks/use-path-plus-purchase';
import { isRunningInExpoGo } from '@/lib/expo-go';

type IconName = SymbolViewProps['name'];

const FEATURES: { icon: IconName; title: string; body: string }[] = [
  {
    icon: { ios: 'person.2.fill', android: 'groups', web: 'groups' },
    title: 'PATH Connect',
    body: 'Send structured questions to company representatives who opt in to help students.',
  },
  {
    icon: { ios: 'checkmark.message.fill', android: 'rate_review', web: 'rate_review' },
    title: 'Interview Feedback & Growth',
    body: 'Companies can share real, approved feedback after your interviews — never invented, never internal notes.',
  },
  {
    icon: { ios: 'doc.text.magnifyingglass', android: 'manage_search', web: 'manage_search' },
    title: 'CV Intelligence Pro',
    body: 'See which skills your CV evidences strongly, and which need stronger proof.',
  },
  {
    icon: { ios: 'target', android: 'my_location', web: 'my_location' },
    title: 'Detailed Internship Fit',
    body: 'A clear breakdown of how your profile matches a specific internship’s requirements.',
  },
  {
    icon: { ios: 'map.fill', android: 'map', web: 'map' },
    title: 'Personalized Skill-Gap Roadmap',
    body: 'One list combining your CV gaps, fit checks, and interview feedback into next steps.',
  },
];

function FeatureCard({ icon, title, body }: { icon: IconName; title: string; body: string }) {
  return (
    <View style={styles.card}>
      <View style={styles.cardIcon}>
        <SymbolView name={icon} size={20} tintColor={PathoraColors.teal700} />
      </View>
      <View style={styles.cardCopy}>
        <Text style={styles.cardTitle}>{title}</Text>
        <Text style={styles.cardBody}>{body}</Text>
      </View>
    </View>
  );
}

/** Shown only inside Expo Go — purchasing genuinely cannot work here (see CRITICAL constraint
 *  in the PATH Plus IAP plan: Expo Go has no native StoreKit module). Everything else about the
 *  app, including browsing and applying to internships, stays fully unaffected. */
function ExpoGoNotice() {
  return (
    <PathoraInlineNotice
      tone="info"
      message="In-app purchases need a development or TestFlight build — they can't run inside Expo Go. Everything else in PATH works normally here."
    />
  );
}

/** The real purchase UI — only ever mounted outside Expo Go (see PaywallScreen below), so it's
 *  safe for this to call usePathPlusPurchase unconditionally. */
function NativePurchaseSection() {
  const {
    connected,
    product,
    isLoadingProduct,
    isPurchasing,
    isRestoring,
    guidance,
    error,
    loadProduct,
    purchase,
    restore,
    manageSubscription,
    clearGuidance,
  } = usePathPlusPurchase();

  useEffect(() => {
    if (connected) {
      void loadProduct();
    }
    // loadProduct is stable across renders (useCallback); only re-run when the store connects.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [connected]);

  const purchaseGranted = guidance?.key === 'access_granted';

  return (
    <View style={styles.purchaseSection}>
      {!connected ? (
        <View style={styles.connectingRow}>
          <ActivityIndicator color={PathoraColors.teal600} />
          <Text style={styles.connectingText}>Connecting to the App Store…</Text>
        </View>
      ) : (
        <>
          {purchaseGranted ? (
            <PathoraInlineNotice tone="success" message="You're on PATH Plus. Every feature above is unlocked." />
          ) : (
            <>
              {isLoadingProduct || !product ? (
                <View style={styles.connectingRow}>
                  <ActivityIndicator color={PathoraColors.teal600} />
                  <Text style={styles.connectingText}>Loading pricing…</Text>
                </View>
              ) : (
                <View style={styles.priceCard}>
                  <Text style={styles.priceLabel}>PATH Plus — monthly, auto-renewing</Text>
                  <Text style={styles.priceValue}>{product.displayPrice}</Text>
                  <Text style={styles.priceHint}>
                    Billed through your Apple ID. Cancel anytime in your App Store subscription settings.
                  </Text>
                </View>
              )}

              {guidance && !purchaseGranted ? (
                <PathoraInlineNotice
                  tone={guidance.offerPurchase ? 'error' : 'info'}
                  message={guidanceMessage(guidance.key)}
                />
              ) : null}
              {error ? <PathoraInlineNotice tone="error" message={error} /> : null}

              <PathoraButton
                label={isPurchasing ? 'Subscribing…' : 'Subscribe to PATH Plus'}
                variant="primary"
                onPress={() => {
                  clearGuidance();
                  void purchase();
                }}
                disabled={isPurchasing || isRestoring || !product}
                style={styles.subscribeButton}
              />

              <PathoraButton
                label={isRestoring ? 'Restoring…' : 'Restore purchases'}
                variant="secondary"
                onPress={() => {
                  clearGuidance();
                  void restore();
                }}
                disabled={isPurchasing || isRestoring}
                style={styles.restoreButton}
              />
            </>
          )}

          <PathoraButton
            label="Manage subscription"
            variant="secondary"
            onPress={() => void manageSubscription()}
            style={styles.manageButton}
          />
        </>
      )}
    </View>
  );
}

function guidanceMessage(key: NonNullable<ReturnType<typeof usePathPlusPurchase>['guidance']>['key']): string {
  switch (key) {
    case 'payment_pending':
      return 'Your payment is still processing. We’ll unlock PATH Plus as soon as the App Store confirms it.';
    case 'change_pending':
      return 'Your subscription change will take effect at your next billing date.';
    case 'verification_delayed':
      return 'We’re still verifying your purchase. This can take a moment — try restoring purchases shortly.';
    case 'owned_by_another_account':
      return 'This purchase is already associated with a different PATH account. Contact support if this seems wrong.';
    case 'test_purchase_not_accepted':
      return 'This looks like a sandbox test purchase, which can’t grant PATH Plus on this account.';
    case 'purchase_not_valid':
      return 'We couldn’t verify that purchase. Please try again or contact support.';
    case 'access_pending':
      return 'Almost there — finishing setup for your PATH Plus access.';
    case 'access_granted':
      return 'You’re on PATH Plus.';
    case 'try_again_later':
      return 'Nothing to restore right now. If you believe you already subscribed, please try again shortly.';
    default:
      return 'Something went wrong. Please try again.';
  }
}

function PaywallScreen() {
  const router = useRouter();
  const runningInExpoGo = isRunningInExpoGo();

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      <ScrollView style={{ backgroundColor: PathoraColors.paper }} contentContainerStyle={styles.content} showsVerticalScrollIndicator={false}>
        <PathoraDetailHeader
          horizontalInset={24}
          onBack={() => router.back()}
          eyebrow="PATH PLUS"
          title="Everything to land the role"
          subtitle="Five tools built on your own profile — never shared with companies as a score or ranking."
        />

        <View style={styles.list}>
          {FEATURES.map((feature) => <FeatureCard key={feature.title} {...feature} />)}
        </View>

        {runningInExpoGo ? <ExpoGoNotice /> : <NativePurchaseSection />}
      </ScrollView>
    </SafeAreaView>
  );
}

export default function PaywallRoute() {
  return (
    <OnboardingGuard>
      <PaywallScreen />
    </OnboardingGuard>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: PathoraColors.teal700 },
  content: { flexGrow: 1, paddingHorizontal: 24, paddingTop: 12, paddingBottom: 158, gap: 16 },
  list: { gap: 12 },
  card: { ...pathoraCardSurface, flexDirection: 'row', gap: 13, padding: 16 },
  cardIcon: {
    width: 42, height: 42, borderRadius: 13, backgroundColor: PathoraColors.teal100,
    alignItems: 'center', justifyContent: 'center', flexShrink: 0,
  },
  cardCopy: { flex: 1, gap: 4 },
  cardTitle: { fontFamily: PathoraFonts.en.bold, fontSize: 14.5, color: PathoraColors.ink900 },
  cardBody: { fontFamily: PathoraFonts.en.medium, fontSize: 12.5, lineHeight: 19, color: PathoraColors.textSecondary },
  purchaseSection: { gap: PathoraSpacing[12] },
  connectingRow: { flexDirection: 'row', alignItems: 'center', gap: 10, justifyContent: 'center', paddingVertical: PathoraSpacing[16] },
  connectingText: { fontFamily: PathoraFonts.en.medium, fontSize: 13, color: PathoraColors.textSecondary },
  priceCard: { ...pathoraCardSurface, padding: 18, gap: 6, alignItems: 'center' },
  priceLabel: { fontFamily: PathoraFonts.en.semiBold, fontSize: 12.5, color: PathoraColors.textSecondary },
  priceValue: { fontFamily: PathoraFonts.en.extraBold, fontSize: 28, color: PathoraColors.ink900 },
  priceHint: { fontFamily: PathoraFonts.en.medium, fontSize: 11.5, lineHeight: 17, color: PathoraColors.textTertiary, textAlign: 'center' },
  subscribeButton: { marginTop: 4 },
  restoreButton: {},
  manageButton: { marginTop: 4 },
});
