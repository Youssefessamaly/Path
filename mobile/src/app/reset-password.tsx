import { PathoraKeyboardScrollView } from '@/components/pathora-keyboard-form';
import { useLocalSearchParams, useRouter } from 'expo-router';
import { useEffect, useState } from 'react';
import { Alert, KeyboardAvoidingView, Platform, StyleSheet, Text, View } from 'react-native';

import { PathoraDetailHeader } from '@/components/pathora-detail-header';
import { PathoraButton } from '@/components/pathora-button';
import { PathoraInput } from '@/components/pathora-input';
import { PathoraSplitSafeArea } from '@/components/pathora-split-safe-area';
import { PathoraColors, PathoraFonts, PathoraSpacing } from '@/constants/pathora-theme';
import { ApiError, NetworkError, resetPassword } from '@/lib/api';

export default function ResetPasswordScreen() {
  const router = useRouter();
  const params = useLocalSearchParams<{ email?: string; resetToken?: string }>();
  // Read the verified reset token without clearing it before navigation.
  // Clearing it would trigger the missing-token guard and send users to Forgot Password.
  const resetToken = params.resetToken ?? null;
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  useEffect(() => {
    if (!resetToken) {
      router.replace('/forgot-password');
    }
  }, [resetToken, router]);

  const isPasswordValid = newPassword.length >= 8;
  const passwordsMatch = confirmPassword.length > 0 && newPassword === confirmPassword;
  const canSubmit = isPasswordValid && passwordsMatch;

  const handleBack = () => {
    router.back();
  };

  const handleReset = async () => {
    if (!canSubmit || isSubmitting || !resetToken) {
      return;
    }

    setSubmitError(null);
    setIsSubmitting(true);

    try {
      await resetPassword({ resetToken, newPassword });
      // Return to the existing Login screen and remove the reset screens from history.
      // Never clear resetToken here: doing so would trigger the guard above.
      router.dismissTo('/login');
      Alert.alert('Password reset', 'Your password has been reset successfully. Please log in with your new password.');
    } catch (error) {
      if (error instanceof ApiError) {
        setSubmitError('This reset link has expired or is invalid. Please start again.');
      } else if (error instanceof NetworkError) {
        setSubmitError('Unable to reach Path. Please try again.');
      } else {
        setSubmitError('Something went wrong. Please try again.');
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <PathoraSplitSafeArea>
      <KeyboardAvoidingView
        style={styles.flex}
        behavior={Platform.OS === 'web' ? undefined : 'padding'}>
        <PathoraKeyboardScrollView keyboardAvoidingParent
          style={{ backgroundColor: PathoraColors.paper }}
          contentContainerStyle={styles.scrollContent}
          showsVerticalScrollIndicator={false}
          keyboardShouldPersistTaps="handled">
          <PathoraDetailHeader topInset={0} bottomGap={24} eyebrow="PATH" title="Create new password" subtitle="Use a password you haven't used before." onBack={handleBack} />

          <View style={styles.fields}>
            <View>
              <PathoraInput
                label="New password"
                value={newPassword}
                onChangeText={setNewPassword}
                placeholder="Create a new password"
                autoCapitalize="none"
                autoComplete="password-new"
                textContentType="newPassword"
                secureTextEntry
              />
              <Text style={styles.hint}>At least 8 characters</Text>
            </View>

            <View>
              <PathoraInput
                label="Confirm password"
                value={confirmPassword}
                onChangeText={setConfirmPassword}
                placeholder="Re-enter your new password"
                autoCapitalize="none"
                autoComplete="password-new"
                textContentType="newPassword"
                secureTextEntry
              />
              {confirmPassword.length > 0 && !passwordsMatch && (
                <Text style={styles.error}>Passwords don&apos;t match</Text>
              )}
            </View>
          </View>

          {(submitError) ? (<Text style={styles.submitError}>{submitError}</Text>) : null}

          <PathoraButton
            label={isSubmitting ? 'Resetting…' : 'Reset password'}
            variant="primary"
            onPress={handleReset}
            disabled={!canSubmit || isSubmitting}
            style={styles.resetButton}
          />
        </PathoraKeyboardScrollView>
      </KeyboardAvoidingView>
    </PathoraSplitSafeArea>
  );
}

const styles = StyleSheet.create({
  flex: {
    flex: 1,
  },
  scrollContent: {
    flexGrow: 1,
    paddingHorizontal: PathoraSpacing[24],
  },
  fields: {
    gap: PathoraSpacing[20],
    marginBottom: PathoraSpacing[24],
  },
  hint: {
    fontFamily: PathoraFonts.en.regular,
    fontSize: 12,
    color: PathoraColors.textTertiary,
    marginTop: 6,
  },
  error: {
    fontFamily: PathoraFonts.en.regular,
    fontSize: 12,
    color: PathoraColors.error,
    marginTop: 6,
  },
  submitError: {
    fontFamily: PathoraFonts.en.medium,
    fontSize: 13,
    color: PathoraColors.error,
    marginBottom: PathoraSpacing[16],
  },
  resetButton: {
    marginBottom: PathoraSpacing[24],
  },
});
