import { useRouter } from 'expo-router';
import { StyleSheet, Text, View } from 'react-native';

import { PathoraButton } from '@/components/pathora-button';
import { pathoraCardSurface } from '@/components/pathora-card-styles';
import { PathoraColors, PathoraFonts, PathoraSpacing } from '@/constants/pathora-theme';

type Props = {
  /** What specifically needs PATH Plus — e.g. "Sending a PATH Connect request". Keeps the
   *  prompt concrete instead of a generic "upgrade" wall. */
  feature: string;
};

/**
 * Shared prompt shown wherever a PATH Plus-gated action returns 402 (see
 * isPaymentRequiredError), or wherever a screen wants to lead with the upsell before the user
 * even tries the gated action. Never implies a purchase happens here — this always routes to
 * the paywall screen; the actual App Store purchase flow is separate (IAP library integration,
 * its own commit).
 */
export function PathoraPlusPaywall({ feature }: Props) {
  const router = useRouter();
  return (
    <View style={styles.card}>
      <View style={styles.badge}>
        <Text style={styles.badgeText}>PATH PLUS</Text>
      </View>
      <Text style={styles.title}>{feature} is a PATH Plus feature</Text>
      <Text style={styles.body}>
        Upgrade to PATH Plus to unlock this along with PATH Connect, interview coaching, CV
        intelligence, and a personalized skill-gap roadmap.
      </Text>
      <PathoraButton label="See PATH Plus" onPress={() => router.push('/intern/plus/paywall')} style={styles.cta} />
    </View>
  );
}

const styles = StyleSheet.create({
  card: { ...pathoraCardSurface, padding: 20, gap: 12 },
  badge: {
    alignSelf: 'flex-start',
    backgroundColor: PathoraColors.amber100,
    borderRadius: 999,
    paddingHorizontal: 10,
    paddingVertical: 4,
  },
  badgeText: {
    fontFamily: PathoraFonts.en.extraBold,
    fontSize: 11,
    letterSpacing: 1,
    color: PathoraColors.amberTextOnTint,
  },
  title: { fontFamily: PathoraFonts.en.extraBold, fontSize: 17, lineHeight: 23, color: PathoraColors.ink900 },
  body: { fontFamily: PathoraFonts.en.medium, fontSize: 13.5, lineHeight: 21, color: PathoraColors.textSecondary },
  cta: { marginTop: PathoraSpacing[4] },
});
