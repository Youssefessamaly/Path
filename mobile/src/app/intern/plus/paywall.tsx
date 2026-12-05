import { useRouter } from 'expo-router';
import { SymbolView, type SymbolViewProps } from 'expo-symbols';
import { ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { OnboardingGuard } from '@/components/onboarding/onboarding-guard';
import { pathoraCardSurface } from '@/components/pathora-card-styles';
import { PathoraDetailHeader } from '@/components/pathora-detail-header';
import { PathoraInlineNotice } from '@/components/pathora-inline-notice';
import { PathoraColors, PathoraFonts } from '@/constants/pathora-theme';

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

function PaywallScreen() {
  const router = useRouter();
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

        <PathoraInlineNotice
          tone="info"
          message="Purchasing PATH Plus through the App Store is coming soon. Applying and browsing internships stays free and unlimited either way."
        />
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
});
