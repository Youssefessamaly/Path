import { PathoraKeyboardScrollView } from '@/components/pathora-keyboard-form';
import { useLocalSearchParams, useRouter } from 'expo-router';
import { useState } from 'react';
import { Alert, KeyboardAvoidingView, Platform, Pressable, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { PathoraDetailHeader } from '@/components/pathora-detail-header';
import { PathoraButton } from '@/components/pathora-button';
import { PathoraInput } from '@/components/pathora-input';
import { PathoraColors, PathoraFonts, PathoraSpacing } from '@/constants/pathora-theme';
import { useAuth } from '@/context/auth-context';
import { ApiError, NetworkError } from '@/lib/api';
import { getAccessToken } from '@/lib/auth-token';
import { resolveCompanyPostAuthRoute, resolveInternPostAuthRoute } from '@/lib/onboarding';

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export default function LoginScreen() {
  const router = useRouter();
  const { registered, sessionExpired } = useLocalSearchParams<{
    registered?: 'student' | 'company';
    sessionExpired?: string;
  }>();
  const { signIn } = useAuth();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  const isEmailValid = EMAIL_PATTERN.test(email);
  const isPasswordValid = password.length > 0;
  const canSubmit = isEmailValid && isPasswordValid;
  let registrationMessage: string | null = null;
  if (registered === 'company') {
    registrationMessage = 'Company account created successfully. Log in to continue.';
  } else if (registered === 'student') {
    registrationMessage = 'Student account created successfully. Log in to continue.';
  }
  // Set by the root layout/splash when a stored or in-use session is no longer valid — never
  // shown for an ordinary wrong-password attempt, which never carries this param.
  const sessionExpiredMessage = sessionExpired === '1' ? 'Your session expired. Please sign in again.' : null;

  const handleForgotPassword = () => {
    router.push('/forgot-password');
  };

  const handleLogin = async () => {
    if (!canSubmit || isSubmitting) {
      return;
    }

    setSubmitError(null);
    setIsSubmitting(true);

    try {
      const currentUser = await signIn({ email: email.trim(), password });

      if (currentUser.role === 'INTERN') {
        try {
          const token = await getAccessToken();
          if (!token) {
            throw new Error('Missing access token after sign-in');
          }
          router.replace(await resolveInternPostAuthRoute(token));
        } catch {
          // Signed in, but couldn't determine onboarding status (e.g. network hiccup) —
          // don't guess where to send them. Stay on login rather than risk skipping
          // onboarding.
          setSubmitError('Unable to load your profile. Please try again.');
        }
        return;
      }

      if (currentUser.role === 'COMPANY') {
        try {
          const token = await getAccessToken();
          if (!token) {
            throw new Error('Missing access token after sign-in');
          }
          router.replace(await resolveCompanyPostAuthRoute(token));
        } catch {
          // Signed in, but couldn't determine onboarding/approval status (e.g. network
          // hiccup) — don't guess where to send them. Stay on login rather than risk
          // skipping onboarding or showing the wrong approval screen.
          setSubmitError('Unable to load your company profile. Please try again.');
        }
        return;
      }

      Alert.alert('Success', `Logged in successfully as ${currentUser.role}`);
    } catch (error) {
      if (error instanceof ApiError) {
        setSubmitError(error.status === 401 ? 'Invalid email or password.' : error.message);
      } else if (error instanceof NetworkError) {
        setSubmitError('Unable to reach Path. Please try again.');
      } else {
        setSubmitError('Something went wrong. Please try again.');
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleSignUp = () => {
    router.push('/account-type');
  };

  return (
    <SafeAreaView style={styles.bottomSafeArea} edges={['bottom']}>
      <SafeAreaView style={styles.safeArea} edges={['top']}>
        <KeyboardAvoidingView style={styles.flex} behavior={Platform.OS === 'web' ? undefined : 'padding'}>
          <PathoraKeyboardScrollView keyboardAvoidingParent
            style={{ backgroundColor: PathoraColors.paper }}
            contentContainerStyle={styles.scrollContent}
            showsVerticalScrollIndicator={false}
            keyboardShouldPersistTaps="handled"
            keyboardDismissMode="on-drag">
        <PathoraDetailHeader topInset={0} bottomGap={24} eyebrow="PATH" title="Welcome back" subtitle="Log in to keep tracking your applications." onBack={() => router.replace('/welcome')} />

        {(registrationMessage) ? (<Text style={styles.successMessage}>{registrationMessage}</Text>) : null}
        {(sessionExpiredMessage) ? (<Text style={styles.noticeMessage}>{sessionExpiredMessage}</Text>) : null}

        <View style={styles.fields}>
          <PathoraInput
            label="Email address"
            value={email}
            onChangeText={setEmail}
            placeholder="you@example.com"
            keyboardType="email-address"
            autoCapitalize="none"
            autoComplete="email"
            textContentType="emailAddress"
          />

          <View>
            <PathoraInput
              label="Password"
              value={password}
              onChangeText={setPassword}
              placeholder="Enter your password"
              autoCapitalize="none"
              autoComplete="password"
              textContentType="password"
              secureTextEntry
            />
            <Pressable
              onPress={handleForgotPassword}
              hitSlop={8}
              style={styles.forgotPasswordButton}>
              <Text style={styles.forgotPasswordText}>Forgot password?</Text>
            </Pressable>
          </View>
        </View>

        {(submitError) ? (<Text style={styles.submitError}>{submitError}</Text>) : null}

        <PathoraButton
          label={isSubmitting ? 'Logging in…' : 'Log in'}
          variant="primary"
          onPress={handleLogin}
          disabled={!canSubmit || isSubmitting}
          style={styles.loginButton}
        />

        <View style={styles.footer}>
          <Text style={styles.footerText}>Don&apos;t have an account? </Text>
          <Pressable onPress={handleSignUp} hitSlop={8}>
            <Text style={styles.footerLink}>Sign up</Text>
          </Pressable>
        </View>
          </PathoraKeyboardScrollView>
        </KeyboardAvoidingView>
      </SafeAreaView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  // The bottom inset uses the paper color, while the top status bar stays teal.
  bottomSafeArea: {
    flex: 1,
    backgroundColor: PathoraColors.paper,
  },
  safeArea: {
    flex: 1,
    backgroundColor: PathoraColors.teal700,
  },
  flex: { flex: 1 },
  scrollContent: {
    flexGrow: 1,
    paddingHorizontal: PathoraSpacing[24],
  },
  successMessage: {
    fontFamily: PathoraFonts.en.medium,
    fontSize: 13,
    lineHeight: 19,
    color: PathoraColors.teal600,
    marginTop: -PathoraSpacing[16],
    marginBottom: PathoraSpacing[24],
  },
  noticeMessage: {
    fontFamily: PathoraFonts.en.medium,
    fontSize: 13,
    lineHeight: 19,
    color: PathoraColors.amber600,
    marginTop: -PathoraSpacing[16],
    marginBottom: PathoraSpacing[24],
  },
  fields: {
    gap: PathoraSpacing[20],
    marginBottom: PathoraSpacing[24],
  },
  forgotPasswordButton: {
    alignSelf: 'flex-end',
    marginTop: 10,
  },
  forgotPasswordText: {
    fontFamily: PathoraFonts.en.semiBold,
    fontSize: 13,
    color: PathoraColors.teal600,
  },
  submitError: {
    fontFamily: PathoraFonts.en.medium,
    fontSize: 13,
    color: PathoraColors.error,
    marginBottom: PathoraSpacing[16],
  },
  loginButton: {
    marginBottom: PathoraSpacing[24],
  },
  footer: {
    flexDirection: 'row',
    justifyContent: 'center',
    paddingBottom: PathoraSpacing[24],
  },
  footerText: {
    fontFamily: PathoraFonts.en.regular,
    fontSize: 13.5,
    color: PathoraColors.textSecondary,
  },
  footerLink: {
    fontFamily: PathoraFonts.en.bold,
    fontSize: 13.5,
    color: PathoraColors.teal600,
  },
});
