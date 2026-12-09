import type { ApplicationQuestion } from '@/lib/api';
import { buildApplicationAnswersPayload, findMissingRequiredQuestion } from '@/lib/internship-options';

/**
 * Covers the MULTIPLE_CHOICE answer-draft/payload logic pulled out of the apply wizard
 * (apply.tsx) into these two pure functions specifically so it's unit-testable without
 * rendering the whole multi-step wizard. See internship-options.ts for the shared
 * `Record<questionId, string>` draft shape: free text for SHORT_TEXT/LONG_TEXT, the selected
 * option's id for MULTIPLE_CHOICE.
 */

function question(overrides: Partial<ApplicationQuestion>): ApplicationQuestion {
  return {
    id: 'question-1',
    internshipId: 'internship-1',
    questionText: 'Question',
    questionType: 'SHORT_TEXT',
    required: false,
    displayOrder: 0,
    options: [],
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T00:00:00Z',
    ...overrides,
  };
}

describe('findMissingRequiredQuestion', () => {
  it('flags a required MULTIPLE_CHOICE question with no option selected', () => {
    const mcQuestion = question({
      id: 'mc-1',
      questionType: 'MULTIPLE_CHOICE',
      required: true,
      options: [
        { id: 'opt-remote', optionText: 'Remote', displayOrder: 0 },
        { id: 'opt-hybrid', optionText: 'Hybrid', displayOrder: 1 },
      ],
    });

    expect(findMissingRequiredQuestion([mcQuestion], {})).toBe(mcQuestion);
  });

  it('does not flag a required MULTIPLE_CHOICE question once an option id is recorded', () => {
    const mcQuestion = question({
      id: 'mc-1',
      questionType: 'MULTIPLE_CHOICE',
      required: true,
      options: [{ id: 'opt-remote', optionText: 'Remote', displayOrder: 0 }],
    });

    expect(findMissingRequiredQuestion([mcQuestion], { 'mc-1': 'opt-remote' })).toBeUndefined();
  });

  it('does not flag an optional MULTIPLE_CHOICE question left unanswered', () => {
    const mcQuestion = question({
      id: 'mc-1',
      questionType: 'MULTIPLE_CHOICE',
      required: false,
      options: [{ id: 'opt-remote', optionText: 'Remote', displayOrder: 0 }],
    });

    expect(findMissingRequiredQuestion([mcQuestion], {})).toBeUndefined();
  });

  it('still flags a required SHORT_TEXT/LONG_TEXT question left blank (regression)', () => {
    const shortQuestion = question({ id: 'short-1', questionType: 'SHORT_TEXT', required: true });

    expect(findMissingRequiredQuestion([shortQuestion], { 'short-1': '   ' })).toBe(shortQuestion);
  });
});

describe('buildApplicationAnswersPayload', () => {
  it('submits the selected option id for a MULTIPLE_CHOICE answer', () => {
    const mcQuestion = question({
      id: 'mc-1',
      questionType: 'MULTIPLE_CHOICE',
      required: true,
      options: [
        { id: 'opt-remote', optionText: 'Remote', displayOrder: 0 },
        { id: 'opt-hybrid', optionText: 'Hybrid', displayOrder: 1 },
      ],
    });

    const payload = buildApplicationAnswersPayload([mcQuestion], { 'mc-1': 'opt-hybrid' });

    expect(payload).toEqual([{ questionId: 'mc-1', optionId: 'opt-hybrid' }]);
  });

  it('omits an optional MULTIPLE_CHOICE question with no selection entirely', () => {
    const mcQuestion = question({
      id: 'mc-1',
      questionType: 'MULTIPLE_CHOICE',
      required: false,
      options: [{ id: 'opt-remote', optionText: 'Remote', displayOrder: 0 }],
    });

    expect(buildApplicationAnswersPayload([mcQuestion], {})).toEqual([]);
  });

  it('still submits free-text answer for SHORT_TEXT/LONG_TEXT questions (regression)', () => {
    const shortQuestion = question({ id: 'short-1', questionType: 'SHORT_TEXT', required: true });
    const longQuestion = question({ id: 'long-1', questionType: 'LONG_TEXT', required: false });

    const payload = buildApplicationAnswersPayload([shortQuestion, longQuestion], {
      'short-1': 'Because I love backend engineering.',
      'long-1': 'I am a student passionate about software.',
    });

    expect(payload).toEqual([
      { questionId: 'short-1', answer: 'Because I love backend engineering.' },
      { questionId: 'long-1', answer: 'I am a student passionate about software.' },
    ]);
  });

  it('builds a mixed SHORT_TEXT/LONG_TEXT/MULTIPLE_CHOICE payload in question order', () => {
    const mcQuestion = question({
      id: 'mc-1',
      questionType: 'MULTIPLE_CHOICE',
      required: true,
      displayOrder: 0,
      options: [{ id: 'opt-remote', optionText: 'Remote', displayOrder: 0 }],
    });
    const shortQuestion = question({ id: 'short-1', questionType: 'SHORT_TEXT', required: true, displayOrder: 1 });
    const longQuestion = question({ id: 'long-1', questionType: 'LONG_TEXT', required: true, displayOrder: 2 });

    const payload = buildApplicationAnswersPayload([mcQuestion, shortQuestion, longQuestion], {
      'mc-1': 'opt-remote',
      'short-1': 'Because I love backend engineering.',
      'long-1': 'I am a student passionate about software.',
    });

    expect(payload).toEqual([
      { questionId: 'mc-1', optionId: 'opt-remote' },
      { questionId: 'short-1', answer: 'Because I love backend engineering.' },
      { questionId: 'long-1', answer: 'I am a student passionate about software.' },
    ]);
  });
});
