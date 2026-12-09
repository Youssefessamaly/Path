import { useFocusEffect, useRouter } from 'expo-router';
import { SymbolView } from 'expo-symbols';
import { useCallback, useState } from 'react';
import { ActivityIndicator, Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { OnboardingGuard } from '@/components/onboarding/onboarding-guard';
import { pathoraCardSurface } from '@/components/pathora-card-styles';
import { PathoraButton } from '@/components/pathora-button';
import { PathoraDetailHeader } from '@/components/pathora-detail-header';
import { PathoraInlineNotice } from '@/components/pathora-inline-notice';
import { PathoraPlusPaywall } from '@/components/pathora-plus-paywall';
import { PathoraColors, PathoraFonts } from '@/constants/pathora-theme';
import { useAuth } from '@/context/auth-context';
import { isPaymentRequiredError, listConnectDirectory, type RepresentativeDirectoryEntry } from '@/lib/api';
import { describeOnboardingError } from '@/lib/onboarding';

function RepresentativeCard({ entry, onPress }: { entry: RepresentativeDirectoryEntry; onPress: () => void }) {
  return (
    <Pressable onPress={onPress} accessibilityRole="button" style={({ pressed }) => [styles.card, pressed && styles.cardPressed]}>
      <View style={styles.cardTop}>
        <Text style={styles.name} numberOfLines={1}>{entry.displayName}</Text>
        <SymbolView name={{ ios: 'chevron.right', android: 'chevron_right', web: 'chevron_right' }} size={15} tintColor={PathoraColors.textTertiary} />
      </View>
      <Text style={styles.company} numberOfLines={1}>{entry.title ? `${entry.title} · ${entry.companyName}` : entry.companyName}</Text>
      {entry.bio ? <Text style={styles.bio} numberOfLines={2}>{entry.bio}</Text> : null}
    </Pressable>
  );
}

function ConnectDirectoryScreen() {
  const router = useRouter();
  const { token } = useAuth();
  const [entries, setEntries] = useState<RepresentativeDirectoryEntry[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [paymentRequired, setPaymentRequired] = useState(false);

  const load = useCallback(async () => {
    if (!token) return;
    setError(null);
    setPaymentRequired(false);
    try {
      const data = await listConnectDirectory(token);
      setEntries(data);
    } catch (err) {
      if (isPaymentRequiredError(err)) {
        setPaymentRequired(true);
      } else {
        setError(describeOnboardingError(err));
      }
    }
  }, [token]);

  useFocusEffect(useCallback(() => { void load(); }, [load]));

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      <ScrollView style={{ backgroundColor: PathoraColors.paper }} contentContainerStyle={styles.content} showsVerticalScrollIndicator={false}>
        <PathoraDetailHeader
          horizontalInset={24}
          onBack={() => router.back()}
          eyebrow="PATH CONNECT"
          title="Find a mentor"
          subtitle="Get career guidance directly from company representatives."
        />

        {paymentRequired ? (
          <PathoraPlusPaywall feature="PATH Connect" />
        ) : (
          <>
            <PathoraButton label="My requests" variant="secondary" onPress={() => router.push('/intern/plus/connect/requests')} />

            {error ? <PathoraInlineNotice message={error} /> : null}
            {!error && entries === null ? (
              <View style={styles.loading}><ActivityIndicator color={PathoraColors.teal600} /></View>
            ) : null}

            {entries && entries.length === 0 ? (
              <View style={styles.empty}>
                <Text style={styles.emptyTitle}>No representatives yet</Text>
                <Text style={styles.emptyBody}>Companies will appear here once they opt in to PATH Connect.</Text>
              </View>
            ) : null}

            {entries && entries.length > 0 ? (
              <View style={styles.list}>
                {entries.map((entry) => (
                  <RepresentativeCard
                    key={entry.representativeId}
                    entry={entry}
                    onPress={() => router.push({ pathname: '/intern/plus/connect/[representativeId]', params: { representativeId: entry.representativeId } })}
                  />
                ))}
              </View>
            ) : null}
          </>
        )}
      </ScrollView>
    </SafeAreaView>
  );
}

export default function ConnectDirectoryRoute() {
  return (
    <OnboardingGuard>
      <ConnectDirectoryScreen />
    </OnboardingGuard>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: PathoraColors.teal700 },
  content: { flexGrow: 1, paddingHorizontal: 24, paddingTop: 12, paddingBottom: 158, gap: 16 },
  loading: { paddingVertical: 24, alignItems: 'center' },
  empty: {
    borderRadius: 14, backgroundColor: PathoraColors.surface, borderWidth: 1, borderColor: PathoraColors.border,
    paddingVertical: 24, paddingHorizontal: 20, alignItems: 'center', gap: 6,
  },
  emptyTitle: { fontFamily: PathoraFonts.en.extraBold, fontSize: 15, color: PathoraColors.ink900, textAlign: 'center' },
  emptyBody: { fontFamily: PathoraFonts.en.regular, fontSize: 13, lineHeight: 19, color: PathoraColors.textSecondary, textAlign: 'center' },
  list: { gap: 12 },
  card: { ...pathoraCardSurface, padding: 16, gap: 6 },
  cardPressed: { opacity: 0.85 },
  cardTop: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 8 },
  name: { fontFamily: PathoraFonts.en.extraBold, fontSize: 15, color: PathoraColors.ink900, flex: 1 },
  company: { fontFamily: PathoraFonts.en.semiBold, fontSize: 12.5, color: PathoraColors.teal700 },
  bio: { fontFamily: PathoraFonts.en.regular, fontSize: 12.5, lineHeight: 18, color: PathoraColors.textSecondary },
});
