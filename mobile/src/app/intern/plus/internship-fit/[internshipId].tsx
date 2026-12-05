import { useFocusEffect, useLocalSearchParams, useRouter } from 'expo-router';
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
import { getInternshipFit, isPaymentRequiredError, type InternshipFitResult, type MatchedSkill } from '@/lib/api';
import { describeOnboardingError } from '@/lib/onboarding';

function SkillPill({ skill, matched }: { skill: MatchedSkill; matched: boolean }) {
  return (
    <View style={[styles.pill, matched ? styles.pillMatched : styles.pillMissing]}>
      <Text style={[styles.pillText, matched ? styles.pillTextMatched : styles.pillTextMissing]}>{skill.skillName}</Text>
    </View>
  );
}

function FitScoreRing({ score }: { score: number }) {
  return (
    <View style={styles.scoreCard}>
      <Text style={styles.scoreValue}>{score}%</Text>
      <Text style={styles.scoreLabel}>fit score</Text>
    </View>
  );
}

function InternshipFitScreen({ internshipId }: { internshipId: string }) {
  const router = useRouter();
  const { token } = useAuth();
  const [result, setResult] = useState<InternshipFitResult | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [paymentRequired, setPaymentRequired] = useState(false);

  const load = useCallback(async () => {
    if (!token) return;
    setError(null);
    setPaymentRequired(false);
    try {
      const data = await getInternshipFit(token, internshipId);
      setResult(data);
    } catch (err) {
      if (isPaymentRequiredError(err)) {
        setPaymentRequired(true);
      } else {
        setError(describeOnboardingError(err));
      }
    }
  }, [token, internshipId]);

  useFocusEffect(useCallback(() => { void load(); }, [load]));

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      <ScrollView style={{ backgroundColor: PathoraColors.paper }} contentContainerStyle={styles.content} showsVerticalScrollIndicator={false}>
        <PathoraDetailHeader
          horizontalInset={24}
          onBack={() => router.back()}
          eyebrow="PATH PLUS"
          title="Your fit for this role"
          subtitle="Compares your profile's skills against this internship's requirements."
        />

        {paymentRequired ? <PathoraPlusPaywall feature="Detailed Internship Fit" /> : null}
        {error ? <PathoraInlineNotice message={error} /> : null}
        {!error && !paymentRequired && !result ? (
          <View style={styles.loading}><ActivityIndicator color={PathoraColors.teal600} /></View>
        ) : null}

        {result ? (
          <>
            <FitScoreRing score={result.fitScore} />

            <View style={styles.summaryCard}>
              <Text style={styles.summaryText}>{result.summary}</Text>
            </View>

            <Text style={styles.sectionTitle}>Matched skills</Text>
            {result.matchedSkills.length === 0 ? (
              <Text style={styles.emptySection}>No matches found yet.</Text>
            ) : (
              <View style={styles.pillWrap}>
                {result.matchedSkills.map((skill) => <SkillPill key={skill.skillId} skill={skill} matched />)}
              </View>
            )}

            <Text style={styles.sectionTitle}>Missing skills</Text>
            {result.missingSkills.length === 0 ? (
              <Text style={styles.emptySection}>You match every listed requirement.</Text>
            ) : (
              <View style={styles.pillWrap}>
                {result.missingSkills.map((skill) => <SkillPill key={skill.skillId} skill={skill} matched={false} />)}
              </View>
            )}
          </>
        ) : null}
      </ScrollView>
    </SafeAreaView>
  );
}

export default function InternshipFitRoute() {
  const { internshipId } = useLocalSearchParams<{ internshipId: string }>();
  return (
    <OnboardingGuard>
      {internshipId ? <InternshipFitScreen internshipId={internshipId} /> : null}
    </OnboardingGuard>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: PathoraColors.teal700 },
  content: { flexGrow: 1, paddingHorizontal: 24, paddingTop: 12, paddingBottom: 158, gap: 16 },
  loading: { paddingVertical: 24, alignItems: 'center' },
  scoreCard: { ...pathoraCardSurface, padding: 24, alignItems: 'center', gap: 4 },
  scoreValue: { fontFamily: PathoraFonts.en.extraBold, fontSize: 40, color: PathoraColors.teal700 },
  scoreLabel: { fontFamily: PathoraFonts.en.semiBold, fontSize: 12, color: PathoraColors.textSecondary },
  summaryCard: { ...pathoraCardSurface, padding: 18 },
  summaryText: { fontFamily: PathoraFonts.en.medium, fontSize: 13.5, lineHeight: 21, color: PathoraColors.textSecondary },
  sectionTitle: { fontFamily: PathoraFonts.en.extraBold, fontSize: 16, color: PathoraColors.ink900 },
  emptySection: { fontFamily: PathoraFonts.en.regular, fontSize: 13, lineHeight: 19, color: PathoraColors.textSecondary },
  pillWrap: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  pill: { borderRadius: 999, paddingHorizontal: 12, paddingVertical: 7, borderWidth: 1 },
  pillMatched: { backgroundColor: PathoraColors.teal100, borderColor: '#BEDFD7' },
  pillMissing: { backgroundColor: PathoraColors.amber100, borderColor: '#EFD9B2' },
  pillText: { fontFamily: PathoraFonts.en.bold, fontSize: 12.5 },
  pillTextMatched: { color: PathoraColors.teal700 },
  pillTextMissing: { color: PathoraColors.amberTextOnTint },
});
