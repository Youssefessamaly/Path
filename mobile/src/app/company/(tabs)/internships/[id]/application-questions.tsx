import { PathoraKeyboardScrollView } from '@/components/pathora-keyboard-form';
import { useLocalSearchParams, useFocusEffect, useRouter } from 'expo-router';
import { useCallback, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  KeyboardAvoidingView,
  Platform,
  Pressable,
  StyleSheet,
  Text,
  View,
} from 'react-native';

import { PathoraDetailHeader } from '@/components/pathora-detail-header';
import { PathoraFormSection } from '@/components/pathora-form-section';
import { PathoraInlineNotice } from '@/components/pathora-inline-notice';
import { pathoraCardSurface } from '@/components/pathora-card-styles';
import { OnboardingGuard } from '@/components/onboarding/onboarding-guard';
import { OnboardingOptionGroup } from '@/components/onboarding/onboarding-option-group';
import { PathoraButton } from '@/components/pathora-button';
import { PathoraCheckbox } from '@/components/pathora-checkbox';
import { PathoraInput } from '@/components/pathora-input';
import { PathoraSplitSafeArea } from '@/components/pathora-split-safe-area';
import { PathoraColors, PathoraFonts, PathoraRadius, PathoraSpacing } from '@/constants/pathora-theme';
import { useAuth } from '@/context/auth-context';
import {
  ApiError,
  createCompanyApplicationQuestion,
  deleteCompanyApplicationQuestion,
  getCompanyApplicationQuestions,
  NetworkError,
  updateCompanyApplicationQuestion,
  type ApplicationQuestion,
  type ApplicationQuestionType,
  type ApplicationQuestionUpdatePayload,
} from '@/lib/api';
import {
  APPLICATION_QUESTION_TYPE_LABELS,
  APPLICATION_QUESTION_TYPE_OPTIONS,
  nextQuestionDisplayOrder,
} from '@/lib/internship-options';
import { describeOnboardingError } from '@/lib/onboarding';

const LOCKED_MESSAGE =
  'Application questions are locked because this internship has already received an application.';

const MIN_OPTIONS = 2;
const MAX_OPTIONS = 10;

function isLockConflict(error: unknown): boolean {
  return error instanceof ApiError && error.status === 409;
}

/** Validates a MULTIPLE_CHOICE option draft list client-side (trims, drops blanks, checks
 *  count) before ever reaching the backend — mirrors company-web's validatedOptionsOrError. */
function validatedOptionsOrError(
  type: ApplicationQuestionType,
  options: string[],
): { options?: string[]; error?: string } {
  if (type !== 'MULTIPLE_CHOICE') {
    return { options: [] };
  }
  const trimmed = options.map((option) => option.trim()).filter((option) => option.length > 0);
  if (trimmed.length < MIN_OPTIONS || trimmed.length > MAX_OPTIONS) {
    return { error: `Provide between ${MIN_OPTIONS} and ${MAX_OPTIONS} non-blank options.` };
  }
  return { options: trimmed };
}

/** Free-text option list editor for a MULTIPLE_CHOICE question — shared by QuestionCard's edit
 *  mode and the "Add a question" form below. */
function OptionsEditor({ options, onChange }: { options: string[]; onChange: (options: string[]) => void }) {
  const updateOption = (index: number, value: string) => {
    onChange(options.map((option, i) => (i === index ? value : option)));
  };

  const removeOption = (index: number) => {
    onChange(options.filter((_, i) => i !== index));
  };

  const addOption = () => {
    if (options.length >= MAX_OPTIONS) {
      return;
    }
    onChange([...options, '']);
  };

  return (
    <View style={styles.optionsEditor}>
      <Text style={styles.optionsLabel}>Answer options</Text>
      {options.map((option, index) => (
        <View key={index} style={styles.optionRow}>
          <PathoraInput
            label=""
            value={option}
            onChangeText={(value) => updateOption(index, value.slice(0, 200))}
            placeholder={`Option ${index + 1}`}
            style={styles.optionInput}
          />
          <Pressable
            onPress={() => removeOption(index)}
            accessibilityRole="button"
            accessibilityLabel={`Remove option ${index + 1}`}
            hitSlop={8}
            style={styles.optionRemoveButton}>
            <Text style={styles.cardActionTextDestructive}>Remove</Text>
          </Pressable>
        </View>
      ))}
      <PathoraButton
        label="Add option"
        variant="secondary"
        onPress={addOption}
        disabled={options.length >= MAX_OPTIONS}
        style={styles.addOptionButton}
      />
      <Text style={styles.optionsHint}>
        Provide between {MIN_OPTIONS} and {MAX_OPTIONS} options. Students pick exactly one.
      </Text>
    </View>
  );
}

/** The generic 409 copy from friendlyMessageForStatus is auth-specific and wrong here — show
 *  the locked-questions message instead whenever the conflict is this one. */
function describeQuestionError(error: unknown): string {
  if (isLockConflict(error)) {
    return LOCKED_MESSAGE;
  }
  return describeOnboardingError(error);
}

function parseDisplayOrder(raw: string): number | null {
  if (raw.trim().length === 0) {
    return null;
  }
  const parsed = Number(raw);
  return Number.isInteger(parsed) && parsed >= 0 ? parsed : null;
}

function RequiredToggleRow({ checked, onToggle }: { checked: boolean; onToggle: () => void }) {
  return (
    <Pressable onPress={onToggle} style={styles.requiredRow} accessibilityRole="button">
      <PathoraCheckbox checked={checked} onToggle={onToggle} />
      <Text style={styles.requiredLabel}>Required</Text>
    </Pressable>
  );
}

function QuestionCard({
  question,
  disabled,
  onSave,
  onDelete,
}: {
  question: ApplicationQuestion;
  disabled: boolean;
  onSave: (questionId: string, payload: ApplicationQuestionUpdatePayload) => Promise<string | null>;
  onDelete: (questionId: string) => void;
}) {
  const [isEditing, setIsEditing] = useState(false);
  const [text, setText] = useState(question.questionText);
  const [type, setType] = useState<ApplicationQuestionType>(question.questionType);
  const [required, setRequired] = useState(question.required);
  const [order, setOrder] = useState(String(question.displayOrder));
  const [options, setOptions] = useState<string[]>(question.options.map((option) => option.optionText));
  const [isSaving, setIsSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const canSave = text.trim().length > 0 && order.trim().length > 0;

  const handleStartEdit = () => {
    setText(question.questionText);
    setType(question.questionType);
    setRequired(question.required);
    setOrder(String(question.displayOrder));
    setOptions(question.options.map((option) => option.optionText));
    setError(null);
    setIsEditing(true);
  };

  const handleTypeChange = (nextType: ApplicationQuestionType) => {
    setType(nextType);
    if (nextType === 'MULTIPLE_CHOICE' && options.length === 0) {
      setOptions(['', '']);
    }
  };

  const handleCancel = () => {
    setError(null);
    setIsEditing(false);
  };

  const handleSave = async () => {
    if (!canSave || isSaving) {
      return;
    }
    const parsedOrder = parseDisplayOrder(order);
    if (parsedOrder === null) {
      setError('Order must be zero or greater.');
      return;
    }
    const { options: validatedOptions, error: optionsError } = validatedOptionsOrError(type, options);
    if (optionsError) {
      setError(optionsError);
      return;
    }

    setError(null);
    setIsSaving(true);
    const failureMessage = await onSave(question.id, {
      questionText: text.trim(),
      questionType: type,
      required,
      displayOrder: parsedOrder,
      options: validatedOptions,
    });
    setIsSaving(false);

    if (failureMessage) {
      setError(failureMessage);
      return;
    }
    setIsEditing(false);
  };

  if (isEditing) {
    return (
      <View style={styles.card}>
        <View style={styles.cardFields}>
          <PathoraInput
            label="Question"
            value={text}
            onChangeText={(value) => setText(value.slice(0, 500))}
            multiline
            numberOfLines={3}
          />
          <OnboardingOptionGroup
            label="Answer type"
            options={APPLICATION_QUESTION_TYPE_OPTIONS}
            value={type}
            onChange={(value) => handleTypeChange(value as ApplicationQuestionType)}
          />
          {type === 'MULTIPLE_CHOICE' ? <OptionsEditor options={options} onChange={setOptions} /> : null}
          <RequiredToggleRow checked={required} onToggle={() => setRequired((current) => !current)} />
          <PathoraInput
            label="Order"
            value={order}
            onChangeText={(value) => setOrder(value.replace(/\D/g, '').slice(0, 4))}
            keyboardType="number-pad"
          />
        </View>

        {error ? <PathoraInlineNotice message={error} /> : null}

        <View style={styles.editActions}>
          <PathoraButton
            label="Cancel"
            variant="secondary"
            onPress={handleCancel}
            disabled={isSaving}
            style={styles.editActionButton}
          />
          <PathoraButton
            label={isSaving ? 'Saving…' : 'Save'}
            variant="primary"
            onPress={handleSave}
            disabled={!canSave || isSaving}
            style={styles.editActionButton}
          />
        </View>
      </View>
    );
  }

  return (
    <View style={styles.card}>
      <Text style={styles.questionText}>{question.questionText}</Text>

      {question.questionType === 'MULTIPLE_CHOICE' && question.options.length > 0 ? (
        <View style={styles.optionsPreviewRow}>
          {question.options.map((option) => (
            <View key={option.id} style={styles.optionsPreviewChip}>
              <Text style={styles.optionsPreviewText}>{option.optionText}</Text>
            </View>
          ))}
        </View>
      ) : null}

      <View style={styles.badgeRow}>
        <View style={styles.typeBadge}>
          <Text style={styles.typeBadgeText}>{APPLICATION_QUESTION_TYPE_LABELS[question.questionType]}</Text>
        </View>
        <View style={[styles.requiredBadge, question.required ? styles.requiredBadgeOn : styles.requiredBadgeOff]}>
          <Text
            style={[
              styles.requiredBadgeText,
              question.required ? styles.requiredBadgeTextOn : styles.requiredBadgeTextOff,
            ]}>
            {question.required ? 'Required' : 'Optional'}
          </Text>
        </View>
        <Text style={styles.orderText}>Order {question.displayOrder}</Text>
      </View>

      <View style={styles.cardActions}>
        <Pressable
          onPress={handleStartEdit}
          disabled={disabled}
          accessibilityRole="button"
          hitSlop={8}
          style={styles.cardActionButton}>
          <Text style={[styles.cardActionText, disabled && styles.cardActionTextDisabled]}>Edit</Text>
        </Pressable>
        <Pressable
          onPress={() => onDelete(question.id)}
          disabled={disabled}
          accessibilityRole="button"
          hitSlop={8}
          style={styles.cardActionButton}>
          <Text style={[styles.cardActionTextDestructive, disabled && styles.cardActionTextDisabled]}>
            Delete
          </Text>
        </Pressable>
      </View>
    </View>
  );
}

function ApplicationQuestionsScreen({ internshipId }: { internshipId: string }) {
  const router = useRouter();
  const { token } = useAuth();

  const [questions, setQuestions] = useState<ApplicationQuestion[] | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [isLocked, setIsLocked] = useState(false);

  const [newQuestionText, setNewQuestionText] = useState('');
  const [newQuestionType, setNewQuestionType] = useState<ApplicationQuestionType>('SHORT_TEXT');
  const [newRequired, setNewRequired] = useState(false);
  const [newDisplayOrder, setNewDisplayOrder] = useState('0');
  const [newOptions, setNewOptions] = useState<string[]>([]);
  const [isAddingQuestion, setIsAddingQuestion] = useState(false);
  const [addError, setAddError] = useState<string | null>(null);

  const handleNewQuestionTypeChange = (nextType: ApplicationQuestionType) => {
    setNewQuestionType(nextType);
    if (nextType === 'MULTIPLE_CHOICE' && newOptions.length === 0) {
      setNewOptions(['', '']);
    }
  };

  const load = useCallback(async () => {
    if (!token) {
      return;
    }
    try {
      const data = await getCompanyApplicationQuestions(token, internshipId);
      setQuestions(data);
      setNewDisplayOrder(String(nextQuestionDisplayOrder(data)));
      setLoadError(null);
    } catch (error) {
      setLoadError(describeOnboardingError(error));
    }
  }, [token, internshipId]);

  useFocusEffect(
    useCallback(() => {
      load();
    }, [load]),
  );

  const canAddQuestion =
    newQuestionText.trim().length > 0 &&
    newQuestionText.trim().length <= 500 &&
    parseDisplayOrder(newDisplayOrder) !== null;

  const resetAddForm = (currentQuestions: ApplicationQuestion[]) => {
    setNewQuestionText('');
    setNewQuestionType('SHORT_TEXT');
    setNewRequired(false);
    setNewDisplayOrder(String(nextQuestionDisplayOrder(currentQuestions)));
    setNewOptions([]);
  };

  const handleAddQuestion = async () => {
    if (!canAddQuestion || isAddingQuestion || !token) {
      return;
    }

    const parsedOrder = parseDisplayOrder(newDisplayOrder);
    if (parsedOrder === null) {
      setAddError('Order must be zero or greater.');
      return;
    }
    const { options: validatedOptions, error: optionsError } = validatedOptionsOrError(newQuestionType, newOptions);
    if (optionsError) {
      setAddError(optionsError);
      return;
    }

    setAddError(null);
    setIsAddingQuestion(true);

    try {
      const created = await createCompanyApplicationQuestion(token, internshipId, {
        questionText: newQuestionText.trim(),
        questionType: newQuestionType,
        required: newRequired,
        displayOrder: parsedOrder,
        options: validatedOptions,
      });
      setQuestions((current) => {
        const next = [...(current ?? []), created];
        resetAddForm(next);
        return next;
      });
    } catch (error) {
      // TEMPORARY DIAGNOSTIC — remove once the add-question failure is root-caused.
      // Never logs the token, headers, or any request/response body beyond ApiError.body
      // (already documented as never containing secrets).
      console.error('Create application question failed:', {
        type: (error as { constructor?: { name?: string } })?.constructor?.name,
        status: error instanceof ApiError ? error.status : undefined,
        body: error instanceof ApiError ? error.body : undefined,
        isNetworkError: error instanceof NetworkError,
        message: error instanceof Error ? error.message : String(error),
      });

      if (isLockConflict(error)) {
        setIsLocked(true);
      }
      setAddError(describeQuestionError(error));
    } finally {
      setIsAddingQuestion(false);
    }
  };

  const handleSaveQuestion = async (
    questionId: string,
    payload: ApplicationQuestionUpdatePayload,
  ): Promise<string | null> => {
    if (!token) {
      return 'Please try again.';
    }
    try {
      const updated = await updateCompanyApplicationQuestion(token, internshipId, questionId, payload);
      setQuestions((current) => (current ?? []).map((question) => (question.id === questionId ? updated : question)));
      return null;
    } catch (error) {
      if (isLockConflict(error)) {
        setIsLocked(true);
      }
      return describeQuestionError(error);
    }
  };

  const handleDeleteQuestion = (questionId: string) => {
    Alert.alert('Delete this question?', 'This removes it from future applications.', [
      { text: 'Cancel', style: 'cancel' },
      {
        text: 'Delete',
        style: 'destructive',
        onPress: async () => {
          if (!token) {
            return;
          }
          try {
            await deleteCompanyApplicationQuestion(token, internshipId, questionId);
            setQuestions((current) => {
              const next = (current ?? []).filter((question) => question.id !== questionId);
              resetAddForm(next);
              return next;
            });
          } catch (error) {
            if (isLockConflict(error)) {
              setIsLocked(true);
            }
            Alert.alert('Something went wrong', describeQuestionError(error));
          }
        },
      },
    ]);
  };

  const handleDone = () => {
    router.replace({ pathname: '/company/internships/[id]', params: { id: internshipId } });
  };

  return (
    <PathoraSplitSafeArea>
      <KeyboardAvoidingView style={styles.flex} behavior={Platform.OS === 'web' ? undefined : 'padding'}>
        <PathoraKeyboardScrollView keyboardAvoidingParent
        style={{ backgroundColor: PathoraColors.paper }}
          contentContainerStyle={styles.scrollContent}
          showsVerticalScrollIndicator={false}
          keyboardShouldPersistTaps="handled">
          <PathoraDetailHeader topInset={0} onBack={() => router.back()} eyebrow="COMPANY WORKSPACE" title="Application questions" subtitle="Customize what candidates answer." />

          {isLocked && (
            <View style={styles.lockedBanner}>
              <Text style={styles.lockedBannerText}>{LOCKED_MESSAGE}</Text>
            </View>
          )}

          {questions === null && !loadError && (
            <View style={styles.centerContent}>
              <ActivityIndicator color={PathoraColors.teal600} />
            </View>
          )}

          {(loadError) ? (
            <View style={styles.centerContent}>
              <Text style={styles.errorText}>{loadError}</Text>
              <PathoraButton label="Try again" variant="secondary" onPress={load} style={styles.retryButton} />
            </View>
          ) : null}

          {questions !== null && !loadError && (
            <>
              {questions.length === 0 ? (
                <View style={styles.emptyState}>
                  <Text style={styles.emptyTitle}>No custom questions yet</Text>
                  <Text style={styles.emptyBody}>
                    Applicants will still submit their CV and standard application details.
                  </Text>
                </View>
              ) : (
                <View style={styles.list}>
                  {questions.map((question) => (
                    <QuestionCard
                      key={question.id}
                      question={question}
                      disabled={isLocked}
                      onSave={handleSaveQuestion}
                      onDelete={handleDeleteQuestion}
                    />
                  ))}
                </View>
              )}

              <PathoraFormSection title="Add a question" description="Make your screening questions clear and relevant." style={styles.addFormSpacing}>

                <View style={styles.cardFields}>
                  <PathoraInput
                    label="Question"
                    value={newQuestionText}
                    onChangeText={(text) => setNewQuestionText(text.slice(0, 500))}
                    placeholder="Why are you interested in this internship?"
                    multiline
                    numberOfLines={3}
                  />

                  <OnboardingOptionGroup
                    label="Answer type"
                    options={APPLICATION_QUESTION_TYPE_OPTIONS}
                    value={newQuestionType}
                    onChange={(value) => handleNewQuestionTypeChange(value as ApplicationQuestionType)}
                  />

                  {newQuestionType === 'MULTIPLE_CHOICE' ? (
                    <OptionsEditor options={newOptions} onChange={setNewOptions} />
                  ) : null}

                  <RequiredToggleRow checked={newRequired} onToggle={() => setNewRequired((current) => !current)} />

                  <PathoraInput
                    label="Order"
                    value={newDisplayOrder}
                    onChangeText={(text) => setNewDisplayOrder(text.replace(/\D/g, '').slice(0, 4))}
                    keyboardType="number-pad"
                  />
                </View>

                {addError ? <PathoraInlineNotice message={addError} /> : null}

                <PathoraButton
                  label={isAddingQuestion ? 'Adding…' : 'Add question'}
                  variant="primary"
                  onPress={handleAddQuestion}
                  disabled={!canAddQuestion || isAddingQuestion || isLocked}
                  style={styles.addButton}
                />
              </PathoraFormSection>
            </>
          )}

          <PathoraButton label="Done" variant="secondary" onPress={handleDone} style={styles.doneButton} />
        </PathoraKeyboardScrollView>
      </KeyboardAvoidingView>
    </PathoraSplitSafeArea>
  );
}

export default function ApplicationQuestionsRoute() {
  const { id } = useLocalSearchParams<{ id: string }>();

  return (
    <OnboardingGuard role="COMPANY">
      {id ? <ApplicationQuestionsScreen internshipId={id} /> : null}
    </OnboardingGuard>
  );
}

const styles = StyleSheet.create({
  flex: {
    flex: 1,
  },
  scrollContent: {
    flexGrow: 1,
    paddingHorizontal: PathoraSpacing[24],
    // Keep breathing room after the final form actions.
    paddingBottom: PathoraSpacing[64] * 3,
  },
  lockedBanner: {
    borderRadius: PathoraRadius[12],
    backgroundColor: PathoraColors.amber100,
    paddingVertical: 12,
    paddingHorizontal: 14,
    marginBottom: PathoraSpacing[20],
  },
  lockedBannerText: {
    fontFamily: PathoraFonts.en.semiBold,
    fontSize: 13,
    lineHeight: 19,
    color: PathoraColors.amber600,
  },
  centerContent: {
    alignItems: 'center',
    justifyContent: 'center',
    paddingVertical: PathoraSpacing[40],
    gap: PathoraSpacing[16],
  },
  errorText: {
    fontFamily: PathoraFonts.en.medium,
    fontSize: 14,
    color: PathoraColors.error,
    textAlign: 'center',
  },
  retryButton: {
    minWidth: 140,
  },
  emptyState: {
    borderRadius: PathoraRadius[14],
    backgroundColor: PathoraColors.surface,
    borderWidth: 1,
    borderColor: PathoraColors.border,
    paddingVertical: PathoraSpacing[24],
    paddingHorizontal: PathoraSpacing[20],
    alignItems: 'center',
    gap: 6,
    marginBottom: PathoraSpacing[20],
  },
  emptyTitle: {
    fontFamily: PathoraFonts.en.bold,
    fontSize: 15,
    color: PathoraColors.ink900,
    textAlign: 'center',
  },
  emptyBody: {
    fontFamily: PathoraFonts.en.regular,
    fontSize: 13,
    lineHeight: 19,
    color: PathoraColors.textSecondary,
    textAlign: 'center',
  },
  list: {
    gap: PathoraSpacing[12],
    marginBottom: PathoraSpacing[20],
  },
  card: { ...pathoraCardSurface, padding: PathoraSpacing[16], gap: PathoraSpacing[12] },
  cardFields: {
    gap: PathoraSpacing[16],
  },
  questionText: {
    fontFamily: PathoraFonts.en.semiBold,
    fontSize: 14.5,
    lineHeight: 20,
    color: PathoraColors.ink900,
  },
  badgeRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: 8,
  },
  typeBadge: {
    borderRadius: PathoraRadius[999],
    backgroundColor: PathoraColors.paper,
    borderWidth: 1,
    borderColor: PathoraColors.borderStrong,
    paddingHorizontal: 10,
    paddingVertical: 4,
  },
  typeBadgeText: {
    fontFamily: PathoraFonts.en.semiBold,
    fontSize: 11.5,
    color: PathoraColors.textSecondary,
  },
  requiredBadge: {
    borderRadius: PathoraRadius[999],
    paddingHorizontal: 10,
    paddingVertical: 4,
  },
  requiredBadgeOn: {
    backgroundColor: PathoraColors.teal100,
  },
  requiredBadgeOff: {
    backgroundColor: PathoraColors.paper,
    borderWidth: 1,
    borderColor: PathoraColors.borderStrong,
  },
  requiredBadgeText: {
    fontFamily: PathoraFonts.en.bold,
    fontSize: 11.5,
    textTransform: 'uppercase',
    letterSpacing: 0.3,
  },
  requiredBadgeTextOn: {
    color: PathoraColors.teal700,
  },
  requiredBadgeTextOff: {
    color: PathoraColors.textTertiary,
  },
  orderText: {
    fontFamily: PathoraFonts.en.medium,
    fontSize: 12,
    color: PathoraColors.textTertiary,
  },
  cardActions: {
    flexDirection: 'row',
    gap: PathoraSpacing[20],
  },
  cardActionButton: {
    paddingVertical: 4,
  },
  cardActionText: {
    fontFamily: PathoraFonts.en.bold,
    fontSize: 13,
    color: PathoraColors.teal700,
  },
  cardActionTextDestructive: {
    fontFamily: PathoraFonts.en.bold,
    fontSize: 13,
    color: PathoraColors.error,
  },
  cardActionTextDisabled: {
    color: PathoraColors.textTertiary,
  },
  editActions: {
    flexDirection: 'row',
    gap: PathoraSpacing[12],
  },
  editActionButton: {
    flex: 1,
  },
  requiredRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  requiredLabel: {
    fontFamily: PathoraFonts.en.semiBold,
    fontSize: 13.5,
    color: PathoraColors.ink900,
  },
  optionsEditor: {
    gap: PathoraSpacing[8],
  },
  optionsLabel: {
    fontFamily: PathoraFonts.en.semiBold,
    fontSize: 13.5,
    color: PathoraColors.ink900,
  },
  optionRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: PathoraSpacing[8],
  },
  optionInput: {
    flex: 1,
  },
  optionRemoveButton: {
    paddingVertical: 4,
    paddingHorizontal: 4,
  },
  addOptionButton: {
    alignSelf: 'flex-start',
  },
  optionsHint: {
    fontFamily: PathoraFonts.en.regular,
    fontSize: 12,
    color: PathoraColors.textTertiary,
  },
  optionsPreviewRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 6,
  },
  optionsPreviewChip: {
    borderRadius: PathoraRadius[999],
    backgroundColor: PathoraColors.paper,
    borderWidth: 1,
    borderColor: PathoraColors.border,
    paddingHorizontal: 10,
    paddingVertical: 4,
  },
  optionsPreviewText: {
    fontFamily: PathoraFonts.en.medium,
    fontSize: 11.5,
    color: PathoraColors.textSecondary,
  },
  addFormSpacing: { marginBottom: PathoraSpacing[24] },
  addButton: {
    marginTop: 4,
  },
  doneButton: {
    marginBottom: PathoraSpacing[24],
  },
});
