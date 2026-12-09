import { useFocusEffect, useLocalSearchParams, useRouter } from 'expo-router';
import { useCallback, useState } from 'react';
import { ActivityIndicator, ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { OnboardingGuard } from '@/components/onboarding/onboarding-guard';
import { pathoraCardSurface } from '@/components/pathora-card-styles';
import { PathoraButton } from '@/components/pathora-button';
import { PathoraDetailHeader } from '@/components/pathora-detail-header';
import { PathoraInlineNotice } from '@/components/pathora-inline-notice';
import { PathoraPlusPaywall } from '@/components/pathora-plus-paywall';
import { PathoraColors, PathoraFonts } from '@/constants/pathora-theme';
import { useAuth } from '@/context/auth-context';
import { isPaymentRequiredError, listPublishedInterviewFeedback, type InternCandidateFeedback } from '@/lib/api';
import { formatDisplayDate } from '@/lib/date';
import { describeOnboardingError } from '@/lib/onboarding';

function FeedbackCard({ feedback }: { feedback: InternCandidateFeedback }) {
  return (
    <View style={styles.card}>
      {feedback.strengths ? (
        <View style={styles.section}>
          <Text style={styles.sectionLabel}>Strengths</Text>
          <Text style={styles.sectionText}>{feedback.strengths}</Text>
        </View>
      ) : null}
      {feedback.growthAreas ? (
        <View style={styles.section}>
          <Text style={styles.sectionLabel}>Growth areas</Text>
          <Text style={styles.sectionText}>{feedback.growthAreas}</Text>
        </View>
      ) : null}
      {feedback.summary ? (
        <View style={styles.section}>
          <Text style={styles.sectionLabel}>Summary</Text>
          <Text style={styles.sectionText}>{feedback.summary}</Text>
        </View>
      ) : null}
      <Text style={styles.date}>Shared {formatDisplayDate(feedback.publishedAt)}</Text>
    </View>
  );
}

function InterviewFeedbackScreen({ applicationId }: { applicationId: string }) {
  const router = useRouter();
  const { token } = useAuth();
  const [feedback, setFeedback] = useState<InternCandidateFeedback[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [paymentRequired, setPaymentRequired] = useState(false);

  const load = useCallback(async () => {
    if (!token) return;
    setError(null);
    setPaymentRequired(false);
    try {
      const data = await listPublishedInterviewFeedback(token, applicationId);
      setFeedback(data);
    } catch (err) {
      if (isPaymentRequiredError(err)) {
        setPaymentRequired(true);
      } else {
        setError(describeOnboardingError(err));
      }
    }
  }, [token, applicationId]);

  useFocusEffect(useCallback(() => { void load(); }, [load]));

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      <ScrollView style={{ backgroundColor: PathoraColors.paper }} contentContainerStyle={styles.content} showsVerticalScrollIndicator={false}>
        <PathoraDetailHeader
          horizontalInset={24}
          onBack={() => router.back()}
          eyebrow="PATH PLUS"
          title="Interview feedback"
          subtitle="Detailed feedback and interview outcomes from companies you've interviewed with."
        />

        {paymentRequired ? <PathoraPlusPaywall feature="Interview Feedback & Growth" /> : null}
        {!paymentRequired && error ? <PathoraInlineNotice message={error} /> : null}
        {!paymentRequired && !error && feedback === null ? (
          <View style={styles.loading}><ActivityIndicator color={PathoraColors.teal600} /></View>
        ) : null}

        {!paymentRequired && feedback && feedback.length === 0 ? (
          <View style={styles.empty}>
            <Text style={styles.emptyTitle}>No feedback shared yet</Text>
            <Text style={styles.emptyBody}>
              If this company interviews you and chooses to share feedback, it will appear here.
            </Text>
          </View>
        ) : null}

        {!paymentRequired && feedback && feedback.length > 0 ? (
          <>
            <View style={styles.list}>
              {feedback.map((item) => <FeedbackCard key={item.sessionId} feedback={item} />)}
            </View>
            <PathoraButton
              label="See coaching in your Skill-Gap Roadmap"
              variant="secondary"
              onPress={() => router.push('/intern/plus/roadmap')}
            />
          </>
        ) : null}
      </ScrollView>
    </SafeAreaView>
  );
}

export default function InterviewFeedbackRoute() {
  const { id } = useLocalSearchParams<{ id: string }>();
  return (
    <OnboardingGuard>
      {id ? <InterviewFeedbackScreen applicationId={id} /> : null}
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
  card: { ...pathoraCardSurface, padding: 18, gap: 14 },
  section: { gap: 4 },
  sectionLabel: { fontFamily: PathoraFonts.en.bold, fontSize: 11, letterSpacing: 1, color: PathoraColors.teal700, textTransform: 'uppercase' },
  sectionText: { fontFamily: PathoraFonts.en.medium, fontSize: 13.5, lineHeight: 21, color: PathoraColors.ink900 },
  date: { fontFamily: PathoraFonts.en.medium, fontSize: 11, color: PathoraColors.textTertiary },
});
