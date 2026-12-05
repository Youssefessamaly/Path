import { useFocusEffect, useRouter } from 'expo-router';
import { SymbolView, type SymbolViewProps } from 'expo-symbols';
import { useCallback, useState } from 'react';
import { ActivityIndicator, Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { OnboardingGuard } from '@/components/onboarding/onboarding-guard';
import { pathoraCardSurface } from '@/components/pathora-card-styles';
import { PathoraButton } from '@/components/pathora-button';
import { PathoraDetailHeader } from '@/components/pathora-detail-header';
import { PathoraInlineNotice } from '@/components/pathora-inline-notice';
import { PathoraColors, PathoraFonts, PathoraSpacing } from '@/constants/pathora-theme';
import { useAuth } from '@/context/auth-context';
import { getSubscriptionStatus, type EntitlementContext } from '@/lib/api';
import { formatDisplayDate } from '@/lib/date';
import { describeOnboardingError } from '@/lib/onboarding';

type IconName = SymbolViewProps['name'];

function FeatureRow({ icon, title, subtitle, onPress }: {
  icon: IconName;
  title: string;
  subtitle: string;
  onPress: () => void;
}) {
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="button"
      accessibilityLabel={title}
      style={({ pressed }) => [styles.row, pressed && styles.rowPressed]}>
      <View style={styles.rowIcon}>
        <SymbolView name={icon} size={19} tintColor={PathoraColors.teal700} />
      </View>
      <View style={styles.rowCopy}>
        <Text style={styles.rowTitle}>{title}</Text>
        <Text style={styles.rowSubtitle}>{subtitle}</Text>
      </View>
      <SymbolView name={{ ios: 'chevron.right', android: 'chevron_right', web: 'chevron_right' }} size={16} tintColor={PathoraColors.textTertiary} />
    </Pressable>
  );
}

function StatusCard({ entitlement, onUpgrade }: { entitlement: EntitlementContext; onUpgrade: () => void }) {
  if (entitlement.active) {
    const isGrace = entitlement.status === 'GRACE';
    return (
      <View style={[styles.statusCard, isGrace ? styles.statusCardWarning : styles.statusCardActive]}>
        <Text style={styles.statusTitle}>{isGrace ? 'Payment needs attention' : 'PATH Plus is active'}</Text>
        <Text style={styles.statusBody}>
          {isGrace
            ? 'Your last payment didn’t go through, but you still have full access while we retry it.'
            : entitlement.currentPeriodEnd
              ? `Renews ${formatDisplayDate(entitlement.currentPeriodEnd)}.`
              : 'Enjoy full access to every PATH Plus feature.'}
        </Text>
      </View>
    );
  }

  return (
    <View style={[styles.statusCard, styles.statusCardInactive]}>
      <Text style={styles.statusTitle}>
        {entitlement.status === null ? 'Try PATH Plus' : 'Your PATH Plus subscription has ended'}
      </Text>
      <Text style={styles.statusBody}>
        Unlock PATH Connect requests, interview coaching, CV intelligence, and a personalized
        skill-gap roadmap.
      </Text>
      <PathoraButton label="See PATH Plus" onPress={onUpgrade} style={styles.statusButton} />
    </View>
  );
}

function PlusHubScreen() {
  const router = useRouter();
  const { token } = useAuth();
  const [entitlement, setEntitlement] = useState<EntitlementContext | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    if (!token) return;
    try {
      const data = await getSubscriptionStatus(token);
      setEntitlement(data);
      setError(null);
    } catch (err) {
      setError(describeOnboardingError(err));
    }
  }, [token]);

  useFocusEffect(useCallback(() => { void load(); }, [load]));

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      <ScrollView style={{ backgroundColor: PathoraColors.paper }} contentContainerStyle={styles.content} showsVerticalScrollIndicator={false}>
        <PathoraDetailHeader
          horizontalInset={24}
          onBack={() => router.back()}
          eyebrow="PATH PLUS"
          title="Your career toolkit"
          subtitle="Career guidance, interview coaching, and intelligence built on your own profile."
        />

        {error ? <PathoraInlineNotice message={error} /> : null}
        {!error && !entitlement ? (
          <View style={styles.loading}><ActivityIndicator color={PathoraColors.teal600} /></View>
        ) : null}
        {entitlement ? <StatusCard entitlement={entitlement} onUpgrade={() => router.push('/intern/plus/paywall')} /> : null}

        <View style={styles.list}>
          <FeatureRow
            icon={{ ios: 'person.2.fill', android: 'groups', web: 'groups' }}
            title="PATH Connect"
            subtitle="Get career guidance directly from company reps — browsing is always free."
            onPress={() => router.push('/intern/plus/connect')}
          />
          <FeatureRow
            icon={{ ios: 'doc.text.magnifyingglass', android: 'manage_search', web: 'manage_search' }}
            title="CV Intelligence"
            subtitle="See which skills your CV evidences strongly, and which need more proof."
            onPress={() => router.push('/intern/plus/cv-analysis')}
          />
          <FeatureRow
            icon={{ ios: 'map.fill', android: 'map', web: 'map' }}
            title="Skill-Gap Roadmap"
            subtitle="A personalized list of what to work on next, from your CV, fit checks, and feedback."
            onPress={() => router.push('/intern/plus/roadmap')}
          />
        </View>
      </ScrollView>
    </SafeAreaView>
  );
}

export default function PlusHubRoute() {
  return (
    <OnboardingGuard>
      <PlusHubScreen />
    </OnboardingGuard>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: PathoraColors.teal700 },
  content: { flexGrow: 1, paddingHorizontal: 24, paddingTop: 12, paddingBottom: 158, gap: 16 },
  loading: { paddingVertical: 24, alignItems: 'center' },
  statusCard: { borderRadius: 18, borderWidth: 1, padding: 18, gap: 10 },
  statusCardActive: { backgroundColor: PathoraColors.teal100, borderColor: '#BEDFD7' },
  statusCardWarning: { backgroundColor: PathoraColors.amber100, borderColor: '#EFD9B2' },
  statusCardInactive: { backgroundColor: PathoraColors.surface, borderColor: PathoraColors.border },
  statusTitle: { fontFamily: PathoraFonts.en.extraBold, fontSize: 16, color: PathoraColors.ink900 },
  statusBody: { fontFamily: PathoraFonts.en.medium, fontSize: 13, lineHeight: 20, color: PathoraColors.textSecondary },
  statusButton: { marginTop: PathoraSpacing[4] },
  list: { gap: 12 },
  row: { ...pathoraCardSurface, flexDirection: 'row', alignItems: 'center', gap: 13, padding: 16 },
  rowPressed: { opacity: 0.8 },
  rowIcon: {
    width: 42, height: 42, borderRadius: 13, backgroundColor: PathoraColors.teal100,
    alignItems: 'center', justifyContent: 'center',
  },
  rowCopy: { flex: 1, gap: 3 },
  rowTitle: { fontFamily: PathoraFonts.en.bold, fontSize: 14.5, color: PathoraColors.ink900 },
  rowSubtitle: { fontFamily: PathoraFonts.en.medium, fontSize: 12, lineHeight: 17, color: PathoraColors.textSecondary },
});
