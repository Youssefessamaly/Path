import { PathoraKeyboardScrollView } from '@/components/pathora-keyboard-form';
import { useRouter } from 'expo-router';
import { useEffect, useState } from 'react';
import { KeyboardAvoidingView, Platform, StyleSheet, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { PathoraDetailHeader } from '@/components/pathora-detail-header';
import { OnboardingGuard } from '@/components/onboarding/onboarding-guard';
import { OnboardingStepHeader } from '@/components/onboarding/onboarding-step-header';
import { PathoraOnboardingCard } from '@/components/pathora-onboarding-card';
import { PathoraInlineNotice } from '@/components/pathora-inline-notice';
import { PathoraButton } from '@/components/pathora-button';
import { PathoraInput } from '@/components/pathora-input';
import { PathoraColors, PathoraSpacing } from '@/constants/pathora-theme';
import { useAuth } from '@/context/auth-context';
import { getCompanyProfileOrNull, updateCompanyProfile } from '@/lib/api';
import { describeOnboardingError, getOnboardingMissingFields } from '@/lib/onboarding';

const EGYPT_PHONE_PATTERN = /^(01[0125]\d{8}|\+201[0125]\d{8})$/;

function CompanyContactScreen() {
  const router = useRouter();
  const { token } = useAuth();

  const [contactName, setContactName] = useState('');
  const [contactPhone, setContactPhone] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;

    (async () => {
      if (!token) {
        return;
      }
      try {
        const profile = await getCompanyProfileOrNull(token);
        if (cancelled || !profile) {
          return;
        }
        setContactName(profile.contactName ?? '');
        setContactPhone(profile.contactPhone ?? '');
      } catch {
        // Best-effort prefill only — leave fields blank if it fails.
      }
    })();

    return () => {
      cancelled = true;
    };
  }, [token]);

  const isPhoneValid = EGYPT_PHONE_PATTERN.test(contactPhone.trim());
  const canFinish = contactName.trim().length > 0 && isPhoneValid;

  const handleBack = () => {
    router.replace('/company/onboarding/details');
  };

  const handleFinish = async () => {
    if (!canFinish || isSubmitting || !token) {
      return;
    }

    setSubmitError(null);
    setIsSubmitting(true);

    try {
      await updateCompanyProfile(token, {
        contactName: contactName.trim(),
        contactPhone: contactPhone.trim(),
      });

      // Required details saved; photo/logo is optional in the final onboarding step.
      router.replace('/company/onboarding/logo');
    } catch (error) {
      const missingFields = getOnboardingMissingFields(error);
      setSubmitError(
        missingFields
          ? `Please complete: ${missingFields.join(', ')}`
          : describeOnboardingError(error),
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      <KeyboardAvoidingView style={styles.flex} behavior={Platform.OS === 'web' ? undefined : 'padding'}>
        <PathoraKeyboardScrollView keyboardAvoidingParent
          style={{ backgroundColor: PathoraColors.paper }}
          contentContainerStyle={styles.scrollContent}
          showsVerticalScrollIndicator={false}
          keyboardShouldPersistTaps="handled">
          <PathoraDetailHeader bottomGap={20} topInset={0} eyebrow="COMPANY SETUP" title="Company profile" subtitle="Set up your company workspace" onBack={handleBack} />

          <OnboardingStepHeader step={3} heading="Contact person" />

          <PathoraOnboardingCard>
            <View style={styles.fields}>
              <PathoraInput
                label="Contact name"
                value={contactName}
                onChangeText={setContactName}
                placeholder="Sara Ahmed"
                autoCapitalize="words"
                textContentType="name"
              />

              <PathoraInput
                label="Contact phone"
                value={contactPhone}
                onChangeText={setContactPhone}
                placeholder="01012345678"
                keyboardType="phone-pad"
                textContentType="telephoneNumber"
              />
            </View>
          </PathoraOnboardingCard>

          <PathoraInlineNotice message={submitError ?? ''} />

          <PathoraButton
            label={isSubmitting ? 'Saving…' : 'Continue'}
            variant="primary"
            onPress={handleFinish}
            disabled={!canFinish || isSubmitting}
            style={styles.finishButton}
          />
        </PathoraKeyboardScrollView>
      </KeyboardAvoidingView>
    </SafeAreaView>
  );
}

export default function CompanyContactRoute() {
  return (
    <OnboardingGuard role="COMPANY">
      <CompanyContactScreen />
    </OnboardingGuard>
  );
}

const styles = StyleSheet.create({
  safeArea: {
    flex: 1,
    backgroundColor: PathoraColors.teal700,
  },
  flex: {
    flex: 1,
    backgroundColor: PathoraColors.paper,
  },
  scrollContent: {
    flexGrow: 1,
    paddingHorizontal: PathoraSpacing[24],
    paddingBottom: PathoraSpacing[40],
  },
  fields: {
    gap: PathoraSpacing[20],
  },
  finishButton: {
    marginBottom: PathoraSpacing[24],
  },
});
