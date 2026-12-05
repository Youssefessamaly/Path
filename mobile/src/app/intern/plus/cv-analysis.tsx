import { useFocusEffect, useRouter } from 'expo-router';
import { useCallback, useState } from 'react';
import { ActivityIndicator, ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { OnboardingGuard } from '@/components/onboarding/onboarding-guard';
import { pathoraCardSurface } from '@/components/pathora-card-styles';
import { PathoraDetailHeader } from '@/components/pathora-detail-header';
import { PathoraInlineNotice } from '@/components/pathora-inline-notice';
import { PathoraPlusPaywall } from '@/components/pathora-plus-paywall';
import { PathoraColors, PathoraFonts } from '@/constants/pathora-theme';
import { useAuth } from '@/context/auth-context';
import { getCvAnalysis, isPaymentRequiredError, type CvAnalysisResult, type EvidenceStrength, type SkillInsight } from '@/lib/api';
import { describeOnboardingError } from '@/lib/onboarding';

const STRENGTH_LABELS: Record<EvidenceStrength, string> = {
  STRONG: 'Strong evidence',
  MODERATE: 'Moderate evidence',
  WEAK: 'Weak evidence',
};

function SkillCard({ insight, tone }: { insight: SkillInsight; tone: 'strong' | 'gap' }) {
  return (
    <View style={styles.skillCard}>
      <View style={styles.skillTop}>
        <Text style={styles.skillName} numberOfLines={1}>{insight.skillName}</Text>
        {insight.strength ? (
          <View style={[styles.strengthBadge, tone === 'strong' ? styles.strengthBadgeStrong : styles.strengthBadgeGap]}>
            <Text style={styles.strengthText}>{STRENGTH_LABELS[insight.strength]}</Text>
          </View>
        ) : null}
      </View>
      {insight.evidenceExcerpt ? <Text style={styles.excerpt} numberOfLines={3}>&ldquo;{insight.evidenceExcerpt}&rdquo;</Text> : null}
    </View>
  );
}

function CvAnalysisScreen() {
  const router = useRouter();
  const { token } = useAuth();
  const [result, setResult] = useState<CvAnalysisResult | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [paymentRequired, setPaymentRequired] = useState(false);

  const load = useCallback(async () => {
    if (!token) return;
    setError(null);
    setPaymentRequired(false);
    try {
      const data = await getCvAnalysis(token);
      setResult(data);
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
          eyebrow="PATH PLUS"
          title="CV Intelligence"
          subtitle="Based only on your CV and the skills you've added — nothing invented."
        />

        {paymentRequired ? <PathoraPlusPaywall feature="CV Intelligence" /> : null}
        {error ? <PathoraInlineNotice message={error} /> : null}
        {!error && !paymentRequired && !result ? (
          <View style={styles.loading}><ActivityIndicator color={PathoraColors.teal600} /></View>
        ) : null}

        {result ? (
          <>
            <View style={styles.summaryCard}>
              <Text style={styles.summaryText}>{result.summary}</Text>
            </View>

            <Text style={styles.sectionTitle}>Strong skills</Text>
            {result.strongSkills.length === 0 ? (
              <Text style={styles.emptySection}>No strongly-evidenced skills yet.</Text>
            ) : (
              <View style={styles.list}>
                {result.strongSkills.map((insight) => <SkillCard key={insight.skillId} insight={insight} tone="strong" />)}
              </View>
            )}

            <Text style={styles.sectionTitle}>Areas to strengthen</Text>
            {result.areasToStrengthen.length === 0 ? (
              <Text style={styles.emptySection}>Nothing flagged right now — nice work.</Text>
            ) : (
              <View style={styles.list}>
                {result.areasToStrengthen.map((insight) => <SkillCard key={insight.skillId} insight={insight} tone="gap" />)}
              </View>
            )}
          </>
        ) : null}
      </ScrollView>
    </SafeAreaView>
  );
}

export default function CvAnalysisRoute() {
  return (
    <OnboardingGuard>
      <CvAnalysisScreen />
    </OnboardingGuard>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: PathoraColors.teal700 },
  content: { flexGrow: 1, paddingHorizontal: 24, paddingTop: 12, paddingBottom: 158, gap: 16 },
  loading: { paddingVertical: 24, alignItems: 'center' },
  summaryCard: { ...pathoraCardSurface, padding: 18 },
  summaryText: { fontFamily: PathoraFonts.en.medium, fontSize: 13.5, lineHeight: 21, color: PathoraColors.textSecondary },
  sectionTitle: { fontFamily: PathoraFonts.en.extraBold, fontSize: 16, color: PathoraColors.ink900 },
  emptySection: { fontFamily: PathoraFonts.en.regular, fontSize: 13, lineHeight: 19, color: PathoraColors.textSecondary },
  list: { gap: 10 },
  skillCard: { ...pathoraCardSurface, padding: 14, gap: 8 },
  skillTop: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 8 },
  skillName: { fontFamily: PathoraFonts.en.bold, fontSize: 14, color: PathoraColors.ink900, flex: 1 },
  strengthBadge: { borderRadius: 999, paddingHorizontal: 9, paddingVertical: 3 },
  strengthBadgeStrong: { backgroundColor: PathoraColors.teal100 },
  strengthBadgeGap: { backgroundColor: PathoraColors.amber100 },
  strengthText: { fontFamily: PathoraFonts.en.bold, fontSize: 10.5, color: PathoraColors.ink700 },
  excerpt: { fontFamily: PathoraFonts.en.regular, fontSize: 12.5, lineHeight: 19, color: PathoraColors.textSecondary, fontStyle: 'italic' },
});
