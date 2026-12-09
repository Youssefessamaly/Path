/**
 * Small centralized API client for the Pathora backend.
 * Never log request bodies here — they may contain passwords.
 */

import { File, Paths, UploadType } from 'expo-file-system';
import type { ImageURISource } from 'react-native';

const API_BASE_URL = process.env.EXPO_PUBLIC_API_BASE_URL;

export class ApiError extends Error {
  status: number;
  /** Best-effort parsed JSON error body, when the server sent one. Never contains secrets. */
  body: unknown;

  constructor(status: number, message: string, body?: unknown) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.body = body;
  }
}

export class NetworkError extends Error {
  constructor(message = 'Unable to reach the server. Check your connection and try again.') {
    super(message);
    this.name = 'NetworkError';
  }
}

/**
 * A request was aborted after REQUEST_TIMEOUT_MS because no response ever arrived — not a
 * confirmed "the server is unreachable" failure. fetch() has no built-in timeout and will hang
 * indefinitely if a connection stalls (a common failure mode on some cellular networks/carrier
 * NATs, where no TCP RST/FIN ever arrives), which is exactly what left the registration screen
 * spinning forever rather than failing. A TimeoutError is a NetworkError (so every existing
 * `instanceof NetworkError` check already handles it) but carries a distinct message: the
 * caller should never assume the underlying operation didn't actually complete server-side —
 * see registerIntern/registerCompany callers, which rely on the backend's existing duplicate-
 * email 409 to tell a retry apart from a genuine first attempt.
 */
export class TimeoutError extends NetworkError {
  constructor(
    message = 'This is taking longer than expected. If you try again and see "an account with this email already exists," it means it already went through — just log in instead.',
  ) {
    super(message);
    this.name = 'TimeoutError';
  }
}

/** No request should ever be able to hang forever — see TimeoutError above. Generous enough
 *  for a slow mobile connection, bounded enough that a stalled connection fails predictably
 *  instead of leaving a spinner running indefinitely. */
const DEFAULT_REQUEST_TIMEOUT_MS = 20000;

type SessionExpiredHandler = () => void;
let sessionExpiredHandler: SessionExpiredHandler | null = null;

/**
 * Registers the single handler invoked when a request that itself carried a bearer token gets
 * a 401 back — the backend's JWT filter rejecting that specific token (expired, malformed, or
 * the account behind it was disabled/changed) is the one unambiguous "this session is no
 * longer valid" signal. Deliberately NOT triggered by: a 401 from an unauthenticated call
 * (e.g. a wrong-password login attempt never carries a token — that's a credentials problem,
 * not a session problem), a 403 (the session is fine, this particular action just isn't
 * permitted), or any network/5xx failure. Pass null to unregister.
 */
export function registerSessionExpiredHandler(handler: SessionExpiredHandler | null): void {
  sessionExpiredHandler = handler;
}

function notifySessionExpiredIfApplicable(status: number, hadToken: boolean): void {
  if (status === 401 && hadToken) {
    sessionExpiredHandler?.();
  }
}

function getBaseUrl(): string {
  if (!API_BASE_URL) {
    throw new Error(
      'EXPO_PUBLIC_API_BASE_URL is not set. Add it to mobile/.env.local (see mobile/.env.example) and restart Metro.',
    );
  }
  return API_BASE_URL;
}

function friendlyMessageForStatus(status: number): string {
  switch (status) {
    case 400:
      return 'Please check your information and try again.';
    case 401:
      return 'Invalid email or password.';
    case 403:
      return 'This account cannot do that right now.';
    case 402:
      return 'This is a PATH Plus feature.';
    case 409:
      return 'An account with this email already exists.';
    default:
      return status >= 500
        ? 'Something went wrong on our end. Please try again later.'
        : 'Something went wrong. Please try again.';
  }
}

type RequestOptions = {
  /** Bearer token for authenticated requests. Never logged. */
  token?: string;
  /** Overrides DEFAULT_REQUEST_TIMEOUT_MS for calls that legitimately need longer (or
   *  shorter) — e.g. a large multipart upload. */
  timeoutMs?: number;
};

async function request<TResponse>(
  method: 'GET' | 'POST' | 'PATCH' | 'DELETE',
  path: string,
  body: unknown,
  options?: RequestOptions,
): Promise<TResponse> {
  const url = `${getBaseUrl()}${path}`;
  const isFormData = body instanceof FormData;
  const headers: Record<string, string> = {
    Accept: 'application/json',
  };
  if (body !== undefined && !isFormData) {
    headers['Content-Type'] = 'application/json';
  }
  // For FormData bodies, deliberately do NOT set Content-Type — fetch/React Native
  // must generate the multipart boundary itself; setting it manually breaks uploads.
  if (options?.token) {
    headers.Authorization = `Bearer ${options.token}`;
  }

  // Every request is bounded — see TimeoutError. A stalled connection now fails predictably
  // instead of leaving a caller's `await` (and any `isSubmitting` spinner built around it)
  // hanging forever.
  const timeoutMs = options?.timeoutMs ?? DEFAULT_REQUEST_TIMEOUT_MS;
  const abortController = new AbortController();
  const timeoutId = setTimeout(() => abortController.abort(), timeoutMs);

  let response: Response;
  try {
    response = await fetch(url, {
      method,
      headers,
      body: body === undefined ? undefined : isFormData ? (body as FormData) : JSON.stringify(body),
      signal: abortController.signal,
    });
  } catch {
    if (abortController.signal.aborted) {
      throw new TimeoutError();
    }
    throw new NetworkError();
  } finally {
    clearTimeout(timeoutId);
  }

  if (!response.ok) {
    let errorBody: unknown;
    try {
      const errorText = await response.text();
      errorBody = errorText ? JSON.parse(errorText) : undefined;
    } catch {
      errorBody = undefined;
    }
    notifySessionExpiredIfApplicable(response.status, Boolean(options?.token));
    throw new ApiError(response.status, friendlyMessageForStatus(response.status), errorBody);
  }

  const text = await response.text();
  if (!text) {
    return undefined as TResponse;
  }

  try {
    return JSON.parse(text) as TResponse;
  } catch {
    throw new ApiError(response.status, 'Received an unexpected response from the server.');
  }
}

/**
 * POSTs JSON to the API and parses a JSON response.
 * Throws NetworkError on connection failure, ApiError on a non-2xx response.
 */
export function apiPost<TResponse>(path: string, body: unknown, options?: RequestOptions): Promise<TResponse> {
  return request<TResponse>('POST', path, body, options);
}

/**
 * GETs JSON from the API, optionally with a bearer token, and parses a JSON response.
 * Throws NetworkError on connection failure, ApiError on a non-2xx response.
 */
export function apiGet<TResponse>(path: string, options?: RequestOptions): Promise<TResponse> {
  return request<TResponse>('GET', path, undefined, options);
}

/**
 * PATCHes JSON to the API and parses a JSON response.
 * Throws NetworkError on connection failure, ApiError on a non-2xx response.
 */
export function apiPatch<TResponse>(path: string, body: unknown, options?: RequestOptions): Promise<TResponse> {
  return request<TResponse>('PATCH', path, body, options);
}

/**
 * DELETEs a resource. Throws NetworkError on connection failure, ApiError on a non-2xx
 * response (including 409 — callers that need to distinguish "locked" conflicts should check
 * `error.status === 409` themselves rather than relying on the generic message).
 */
export function apiDelete<TResponse = void>(path: string, options?: RequestOptions): Promise<TResponse> {
  return request<TResponse>('DELETE', path, undefined, options);
}

/**
 * POSTs a FormData body (multipart/form-data) and parses a JSON response.
 * Throws NetworkError on connection failure, ApiError on a non-2xx response.
 */
export function apiPostForm<TResponse>(
  path: string,
  formData: FormData,
  options?: RequestOptions,
): Promise<TResponse> {
  return request<TResponse>('POST', path, formData, options);
}

/** Resolve only server-issued relative image paths (never arbitrary URLs). */
export function photoImageSource(path: string, token?: string | null): ImageURISource {
  if (!/^\/api\/v1\/profile-images\/(companies|interns)\/[0-9a-f-]{36}\?v=[0-9a-f-]{36}$/i.test(path)) {
    throw new Error('Invalid profile photo URL');
  }
  return { uri: `${getBaseUrl().replace(/\/api\/v1\/?$/, '')}${path}`, ...(token ? { headers: { Authorization: `Bearer ${token}` } } : {}) };
}

export type ProfilePhotoFile = {
  uri: string;
  name: string;
  mimeType: 'image/jpeg' | 'image/png';
  /** Preserve the exact native File object when the picker provides one (important on Android). */
  source?: File;
};

export async function uploadProfilePhoto(
  token: string,
  role: 'INTERN' | 'COMPANY',
  file: ProfilePhotoFile,
): Promise<{ photoUrl: string }> {
  const location = role === 'INTERN' ? '/intern/profile/photo' : '/company/profile/logo';
  const source = file.source ?? new File(file.uri);

  let result: Awaited<ReturnType<File['upload']>>;
  try {
    result = await source.upload(`${getBaseUrl()}${location}`, {
      httpMethod: 'POST',
      uploadType: UploadType.MULTIPART,
      fieldName: 'file',
      mimeType: file.mimeType,
      headers: {
        Accept: 'application/json',
        Authorization: `Bearer ${token}`,
      },
    });
  } catch (error) {
    if (__DEV__) console.error('Profile photo upload failed:', error);
    throw new NetworkError('Could not upload the image.');
  }

  notifySessionExpiredIfApplicable(result.status, true);

  if (result.status < 200 || result.status >= 300) {
    let errorBody: unknown;
    try {
      errorBody = result.body ? JSON.parse(result.body) : undefined;
    } catch {
      errorBody = undefined;
    }
    throw new ApiError(result.status, friendlyMessageForStatus(result.status), errorBody);
  }

  if (!result.body) {
    throw new NetworkError('Image upload completed, but its response was invalid.');
  }

  try {
    return JSON.parse(result.body) as { photoUrl: string };
  } catch {
    throw new NetworkError('Image upload completed, but its response was invalid.');
  }
}

export function deleteProfilePhoto(token: string, role: 'INTERN' | 'COMPANY'): Promise<void> {
  return apiDelete(role === 'INTERN' ? '/intern/profile/photo' : '/company/profile/logo', { token });
}

export type UserRole = 'INTERN' | 'COMPANY' | 'ADMIN';

export type RegisterPayload = {
  email: string;
  password: string;
};

export type RegisterResponse = {
  id: string;
  email: string;
  role: UserRole;
  enabled: boolean;
  createdAt: string;
};

export function registerIntern(payload: RegisterPayload): Promise<RegisterResponse> {
  return apiPost<RegisterResponse>('/auth/register/intern', payload);
}

export function registerCompany(payload: RegisterPayload): Promise<RegisterResponse> {
  return apiPost<RegisterResponse>('/auth/register/company', payload);
}

export type LoginPayload = {
  email: string;
  password: string;
};

export type LoginResponse = {
  accessToken: string;
  tokenType: string;
  userId: string;
  email: string;
  role: UserRole;
};

export type CurrentUserResponse = {
  userId: string;
  email: string;
  role: UserRole;
};

export function login(payload: LoginPayload): Promise<LoginResponse> {
  return apiPost<LoginResponse>('/auth/login', payload);
}

export function getCurrentUser(token: string): Promise<CurrentUserResponse> {
  return apiGet<CurrentUserResponse>('/auth/me', { token });
}

/** Permanently remove the signed-in account after checking the current password. */
export function deleteMyAccount(token: string, password: string): Promise<void> {
  return request<void>('DELETE', '/auth/me', { password }, { token });
}

export type ForgotPasswordPayload = {
  email: string;
};

export type ForgotPasswordResponse = {
  message: string;
};

export type VerifyOtpPayload = {
  email: string;
  code: string;
};

export type VerifyOtpResponse = {
  resetToken: string;
  expiresAt: string;
};

export type ResetPasswordPayload = {
  resetToken: string;
  newPassword: string;
};

export type ResetPasswordResponse = {
  message: string;
};

export function forgotPassword(payload: ForgotPasswordPayload): Promise<ForgotPasswordResponse> {
  return apiPost<ForgotPasswordResponse>('/auth/forgot-password', payload);
}

export function verifyOtp(payload: VerifyOtpPayload): Promise<VerifyOtpResponse> {
  return apiPost<VerifyOtpResponse>('/auth/verify-otp', payload);
}

export function resetPassword(payload: ResetPasswordPayload): Promise<ResetPasswordResponse> {
  return apiPost<ResetPasswordResponse>('/auth/reset-password', payload);
}

export type AcademicLevel = 'HIGH_SCHOOL' | 'UNIVERSITY';

export type InternProfileSkill = {
  id: string;
  name: string;
};

export type InternProfile = {
  photoUrl: string | null;
  id: string;
  userId: string;
  firstName: string | null;
  lastName: string | null;
  dateOfBirth: string | null;
  phoneNumber: string | null;
  institutionName: string | null;
  academicLevel: AcademicLevel | null;
  academicYear: number | null;
  major: string | null;
  expectedGraduationYear: number | null;
  skills: InternProfileSkill[];
  careerInterests: string | null;
  linkedinUrl: string | null;
  onboardingCompleted: boolean;
  cvFileName: string | null;
  cvUploadedAt: string | null;
  /** Pathora catalog skills the backend detected in the most recently uploaded CV —
   * distinct from the intern's manually selected `skills`. Never raw CV text. */
  cvDetectedSkills: InternProfileSkill[];
  createdAt: string;
  updatedAt: string;
};

/**
 * Partial update payload for PATCH /intern/profile.
 * Matching the backend's PATCH semantics: only include the fields you want to change.
 * Omitted fields are left untouched server-side; there is currently no way to clear a
 * field back to null once set (the backend treats an omitted/null field identically).
 */
export type InternProfileUpdatePayload = Partial<{
  firstName: string;
  lastName: string;
  dateOfBirth: string;
  phoneNumber: string;
  institutionName: string;
  academicLevel: AcademicLevel;
  academicYear: number;
  major: string;
  expectedGraduationYear: number;
  skillIds: string[];
  careerInterests: string;
  linkedinUrl: string;
}>;

export function getInternProfile(token: string): Promise<InternProfile> {
  return apiGet<InternProfile>('/intern/profile', { token });
}

/**
 * Same as getInternProfile, but treats a 404 ("no profile started yet") as `null`
 * instead of throwing, since that is an expected, normal state for this endpoint.
 */
export async function getInternProfileOrNull(token: string): Promise<InternProfile | null> {
  try {
    return await getInternProfile(token);
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      return null;
    }
    throw error;
  }
}

export function updateInternProfile(
  token: string,
  payload: InternProfileUpdatePayload,
): Promise<InternProfile> {
  return apiPatch<InternProfile>('/intern/profile', payload, { token });
}

export function getInternSkills(token: string): Promise<InternProfileSkill[]> {
  return apiGet<InternProfileSkill[]>('/intern/skills', { token });
}

/**
 * Resolves `name` against PATH's skill catalog (including known aliases, checked server-side)
 * and returns that existing skill — or, only when nothing matches even case-insensitively,
 * creates a new, explicitly non-standard skill and returns it. Never creates a true duplicate
 * of an existing catalog entry. Shared by both INTERN and COMPANY callers, same as
 * getInternSkills/getCompanySkillCatalog above (same underlying path, see SecurityConfig's
 * carve-out for it).
 */
export function createCustomSkill(token: string, name: string): Promise<InternProfileSkill> {
  return apiPost<InternProfileSkill>('/intern/skills', { name }, { token });
}

export function completeInternOnboarding(token: string): Promise<InternProfile> {
  return apiPost<InternProfile>('/intern/profile/complete', undefined, { token });
}

export type CvUploadResponse = {
  fileName: string;
  contentType: string;
  sizeBytes: number;
  uploadedAt: string;
  /** Pathora catalog skills detected in this CV by the backend — may be empty if none
   * were recognized. Detection happens server-side only; never computed on-device. */
  detectedSkills: InternProfileSkill[];
};

export type CvFileToUpload = {
  /** The exact File object returned by the platform picker. On Android this preserves
   * the Storage Access Framework read grant that can be lost when reconstructing a File
   * later from only its URI. */
  source: File;
  name: string;
  mimeType: string;
};

/**
 * Uploads the intern's CV using Expo FileSystem's native upload path.
 *
 * Android note: do not copy/reconstruct DocumentPicker cache URIs here. Expo Go can reject
 * those paths with a missing READ permission even though the user just selected the file.
 * The caller therefore passes the exact File object returned by File.pickFileAsync(), and
 * File.upload() performs the multipart transfer natively without first reading the whole PDF
 * through File.bytes()/FormData in JavaScript.
 */
export async function uploadInternCv(
  token: string,
  file: CvFileToUpload,
): Promise<CvUploadResponse> {
  const url = `${getBaseUrl()}/intern/profile/cv`;

  let response: Awaited<ReturnType<File['upload']>>;
  try {
    response = await file.source.upload(url, {
      httpMethod: 'POST',
      uploadType: UploadType.MULTIPART,
      fieldName: 'file',
      mimeType: file.mimeType || 'application/pdf',
      headers: {
        Accept: 'application/json',
        Authorization: `Bearer ${token}`,
      },
    });
  } catch (error) {
    console.error('CV upload failed:', error);
    throw new NetworkError();
  }

  notifySessionExpiredIfApplicable(response.status, true);

  if (response.status < 200 || response.status >= 300) {
    let errorBody: unknown;

    try {
      errorBody = response.body
        ? JSON.parse(response.body)
        : undefined;
    } catch {
      errorBody = undefined;
    }

    throw new ApiError(
      response.status,
      friendlyMessageForStatus(response.status),
      errorBody,
    );
  }

  if (!response.body) {
    throw new ApiError(
      response.status,
      'Received an unexpected response from the server.',
    );
  }

  try {
    return JSON.parse(response.body) as CvUploadResponse;
  } catch {
    throw new ApiError(
      response.status,
      'Received an unexpected response from the server.',
    );
  }
}

/**
 * Downloads the authenticated intern's current profile CV to the app cache. The backend
 * resolves the CV from the authenticated user, so no storage key or public file URL is ever
 * exposed to the client. Callers can open/share the returned local file URI.
 */
export async function downloadInternCv(token: string): Promise<File> {
  const url = `${getBaseUrl()}/intern/profile/cv`;
  const destination = new File(Paths.cache, 'pathora-profile-cv.pdf');

  try {
    return await File.downloadFileAsync(url, destination, {
      headers: { Authorization: `Bearer ${token}` },
      idempotent: true,
    });
  } catch {
    throw new NetworkError('Unable to download your CV. Please try again.');
  }
}

export type CompanyProfile = {
  logoUrl: string | null;
  id: string;
  userId: string;
  companyName: string | null;
  industry: string | null;
  companySize: string | null;
  location: string | null;
  website: string | null;
  description: string | null;
  contactName: string | null;
  contactPhone: string | null;
  onboardingCompleted: boolean;
  completedAt: string | null;
  createdAt: string;
  updatedAt: string;
};

/**
 * Partial update payload for PATCH /company/profile.
 * Matching the backend's PATCH semantics: only include the fields you want to change.
 * Omitted fields are left untouched server-side.
 */
export type CompanyProfileUpdatePayload = Partial<{
  companyName: string;
  industry: string;
  companySize: string;
  location: string;
  website: string;
  description: string;
  contactName: string;
  contactPhone: string;
}>;

export function getCompanyProfile(token: string): Promise<CompanyProfile> {
  return apiGet<CompanyProfile>('/company/profile', { token });
}

/**
 * Same as getCompanyProfile, but treats a 404 ("no profile started yet") as `null`
 * instead of throwing, since that is an expected, normal state for this endpoint.
 */
export async function getCompanyProfileOrNull(token: string): Promise<CompanyProfile | null> {
  try {
    return await getCompanyProfile(token);
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      return null;
    }
    throw error;
  }
}

export function updateCompanyProfile(
  token: string,
  payload: CompanyProfileUpdatePayload,
): Promise<CompanyProfile> {
  return apiPatch<CompanyProfile>('/company/profile', payload, { token });
}

export function completeCompanyOnboarding(token: string): Promise<CompanyProfile> {
  return apiPost<CompanyProfile>('/company/profile/complete', undefined, { token });
}

export type CompanyApprovalStatus = 'PENDING' | 'APPROVED' | 'REJECTED';

/** Mirrors the backend's CompanyApprovalStatusResponse exactly. Deliberately minimal — no
 *  rejection reason or reviewer identity is returned by the backend, so none is shown here. */
export type CompanyApprovalStatusResponse = {
  status: CompanyApprovalStatus;
  reviewedAt: string | null;
};

/** PENDING and REJECTED companies can still authenticate (see AuthService.login) — this
 *  endpoint is how the app tells them apart from APPROVED once signed in. Never implies
 *  marketplace access on its own; the backend's CompanyApprovalGuard is what actually enforces
 *  that on every marketplace request regardless of what this returns. */
export function getCompanyApprovalStatus(token: string): Promise<CompanyApprovalStatusResponse> {
  return apiGet<CompanyApprovalStatusResponse>('/company/approval-status', { token });
}

export type InternshipWorkMode = 'ONSITE' | 'HYBRID' | 'REMOTE';
export type InternshipStatus = 'OPEN' | 'CLOSED';

/**
 * INTERNAL = applicants complete their application inside Pathora (optionally answering
 * company-configured questions). EXTERNAL = applicants are redirected to the company's own
 * application page at externalApplicationUrl. Never shown to users as this raw enum label —
 * see APPLICATION_METHOD_LABELS in @/lib/internship-options.
 */
export type ApplicationMethod = 'INTERNAL' | 'EXTERNAL';

export type CompanyInternship = {
  id: string;
  companyName: string;
  title: string;
  description: string;
  location: string;
  workMode: InternshipWorkMode;
  applicationDeadline: string;
  startDate: string | null;
  durationMonths: number | null;
  status: InternshipStatus;
  skills: InternProfileSkill[];
  targetMajors: string[];
  /** Optional eligibility restrictions (V48) — distinct from targetMajors (feed-scoring only).
   *  Empty means open to every university/major. Not a PATH Plus feature. */
  allowedUniversities: string[];
  allowedMajors: string[];
  minimumAcademicYear: number | null;
  applicationMethod: ApplicationMethod;
  /** Always null for INTERNAL; a validated http(s) URL for EXTERNAL. */
  externalApplicationUrl: string | null;
  createdAt: string;
  updatedAt: string;
};

export type CompanyInternshipCreatePayload = {
  title: string;
  description: string;
  location: string;
  workMode: InternshipWorkMode;
  applicationDeadline: string;
  startDate?: string;
  durationMonths?: number;
  skillIds: string[];
  targetMajors?: string[];
  allowedUniversities?: string[];
  allowedMajors?: string[];
  minimumAcademicYear?: number | null;
  applicationMethod: ApplicationMethod;
  /** Required (and only meaningful) when applicationMethod is EXTERNAL; omit for INTERNAL. */
  externalApplicationUrl?: string;
};

/**
 * Partial update payload for PATCH /company/internships/{id}.
 * Matching the backend's PATCH semantics: only include the fields you want to change.
 * Omitted fields are left untouched server-side; skillIds/targetMajors, when included,
 * fully replace the internship's skill set / target-major set.
 * minimumAcademicYear is intentionally NOT folded into the Partial<> below: the backend
 * distinguishes omitted (preserve), a number (replace), and explicit null (clear) — Partial<>
 * alone can only express "omitted vs a value," never "present but null." Omit this key from
 * the request object entirely to preserve the existing value; include it as `null` to clear.
 * externalApplicationUrl needs no such null-clearing from the client: the backend already
 * auto-clears it whenever the final applicationMethod resolves to INTERNAL, so switching to
 * INTERNAL only needs `applicationMethod: 'INTERNAL'` with externalApplicationUrl omitted.
 */
export type CompanyInternshipUpdatePayload = Partial<{
  title: string;
  description: string;
  location: string;
  workMode: InternshipWorkMode;
  applicationDeadline: string;
  startDate: string;
  durationMonths: number;
  skillIds: string[];
  targetMajors: string[];
  allowedUniversities: string[];
  allowedMajors: string[];
  applicationMethod: ApplicationMethod;
  externalApplicationUrl: string;
}> & {
  minimumAcademicYear?: number | null;
};

export function createCompanyInternship(
  token: string,
  payload: CompanyInternshipCreatePayload,
): Promise<CompanyInternship> {
  return apiPost<CompanyInternship>('/company/internships', payload, { token });
}

export function getCompanyInternships(token: string): Promise<CompanyInternship[]> {
  return apiGet<CompanyInternship[]>('/company/internships', { token });
}

export function getCompanyInternship(token: string, internshipId: string): Promise<CompanyInternship> {
  return apiGet<CompanyInternship>(`/company/internships/${internshipId}`, { token });
}

export function updateCompanyInternship(
  token: string,
  internshipId: string,
  payload: CompanyInternshipUpdatePayload,
): Promise<CompanyInternship> {
  return apiPatch<CompanyInternship>(`/company/internships/${internshipId}`, payload, { token });
}

export function closeCompanyInternship(token: string, internshipId: string): Promise<CompanyInternship> {
  return apiPost<CompanyInternship>(`/company/internships/${internshipId}/close`, undefined, { token });
}

/**
 * A company-configured application question shown to interns applying to an INTERNAL
 * internship. Never shown to users as this raw enum label — see
 * APPLICATION_QUESTION_TYPE_LABELS in @/lib/internship-options.
 */
export type ApplicationQuestionType = 'SHORT_TEXT' | 'LONG_TEXT' | 'MULTIPLE_CHOICE';

/** Mirrors the backend's InternshipApplicationQuestionOptionResponse. */
export type ApplicationQuestionOption = {
  id: string;
  optionText: string;
  displayOrder: number;
};

export type ApplicationQuestion = {
  id: string;
  internshipId: string;
  questionText: string;
  questionType: ApplicationQuestionType;
  required: boolean;
  displayOrder: number;
  /** Always empty for SHORT_TEXT/LONG_TEXT; 2-10 entries, in order, for MULTIPLE_CHOICE —
   *  single-select only (radio buttons). */
  options: ApplicationQuestionOption[];
  createdAt: string;
  updatedAt: string;
};

export type ApplicationQuestionCreatePayload = {
  questionText: string;
  questionType: ApplicationQuestionType;
  required: boolean;
  displayOrder: number;
  /** Required (2-10 non-blank entries) when questionType is MULTIPLE_CHOICE; omit/leave empty
   *  otherwise. */
  options?: string[];
};

/**
 * Partial update payload for PATCH .../application-questions/{questionId}.
 * Matching the backend's PATCH semantics: only include the fields you want to change.
 */
export type ApplicationQuestionUpdatePayload = Partial<ApplicationQuestionCreatePayload>;

/** Questions are returned in the order the backend considers canonical — never re-sort. */
export function getCompanyApplicationQuestions(
  token: string,
  internshipId: string,
): Promise<ApplicationQuestion[]> {
  return apiGet<ApplicationQuestion[]>(`/company/internships/${internshipId}/application-questions`, { token });
}

/**
 * Throws ApiError with status 409 if this internship has already received its first
 * application — questions are frozen at that point. Callers should check
 * `error.status === 409` to show a specific "locked" message rather than a generic one.
 */
export function createCompanyApplicationQuestion(
  token: string,
  internshipId: string,
  payload: ApplicationQuestionCreatePayload,
): Promise<ApplicationQuestion> {
  return apiPost<ApplicationQuestion>(
    `/company/internships/${internshipId}/application-questions`,
    payload,
    { token },
  );
}

/** Same 409-when-locked behavior as createCompanyApplicationQuestion. */
export function updateCompanyApplicationQuestion(
  token: string,
  internshipId: string,
  questionId: string,
  payload: ApplicationQuestionUpdatePayload,
): Promise<ApplicationQuestion> {
  return apiPatch<ApplicationQuestion>(
    `/company/internships/${internshipId}/application-questions/${questionId}`,
    payload,
    { token },
  );
}

/** Same 409-when-locked behavior as createCompanyApplicationQuestion. */
export function deleteCompanyApplicationQuestion(
  token: string,
  internshipId: string,
  questionId: string,
): Promise<void> {
  return apiDelete<void>(`/company/internships/${internshipId}/application-questions/${questionId}`, { token });
}

/**
 * The single backend ApplicationStatus enum, as seen from the company side — identical values
 * to InternApplicationStatus (there is only one status model; see PART 10 of the applicant
 * management milestone), named separately so company-side call sites don't borrow an
 * intern-named type.
 */
export type CompanyApplicationStatus = 'APPLIED' | 'ACCEPTED' | 'REJECTED';

/**
 * The company's view of one applicant for one of its own internships. Mirrors the backend's
 * CompanyApplicationListItemResponse field-for-field — deliberately lighter than
 * CompanyApplicationDetail (no CV, cover letter, or answers; see getCompanyInternshipApplications).
 */
export type CompanyApplicationListItem = {
  applicantPhotoUrl: string | null;
  applicationId: string;
  internshipId: string;
  applicantName: string | null;
  status: CompanyApplicationStatus;
  appliedAt: string;
  institutionName: string | null;
  academicLevel: AcademicLevel | null;
  academicYear: number | null;
  major: string | null;
};

/** Mirrors the backend's CompanyApplicationDetailResponse.Applicant nested record. Deliberately
 *  excludes date of birth and phone number — the backend never sends them to this endpoint. */
export type CompanyApplicationApplicant = {
  photoUrl: string | null;
  internProfileId: string;
  firstName: string | null;
  lastName: string | null;
  institutionName: string | null;
  academicLevel: AcademicLevel | null;
  academicYear: number | null;
  major: string | null;
  expectedGraduationYear: number | null;
  skills: InternProfileSkill[];
  /** Pathora catalog skills the backend detected in the applicant's CV — distinct from the
   *  applicant's manually selected `skills`, shown separately in the UI. */
  cvDetectedSkills: InternProfileSkill[];
};

/** Mirrors the backend's CompanyApplicationDetailResponse.CvSnapshot nested record — metadata
 *  only. The backend deliberately never sends a storageKey; use downloadCompanyApplicationCv
 *  to fetch the actual bytes through the authenticated endpoint. */
export type CompanyApplicationCvSnapshot = {
  fileName: string;
  contentType: string;
  sizeBytes: number;
  uploadedAt: string;
};

export type CompanyApplicationAnswer = {
  questionId: string;
  questionText: string;
  questionType: ApplicationQuestionType;
  required: boolean;
  displayOrder: number;
  answer: string;
  /** The selected option's id, for a MULTIPLE_CHOICE answer only — null for SHORT_TEXT/
   *  LONG_TEXT. `answer` above already holds that option's text, so this is only needed to
   *  highlight the exact chosen option rather than matching on text. */
  selectedOptionId: string | null;
};

/**
 * The company's full view of a single application, including the immutable question/answer
 * snapshots as submitted — never the internship's current live questions (see
 * getCompanyApplicationDetail). Mirrors the backend's CompanyApplicationDetailResponse.
 */
export type CompanyApplicationDetail = {
  applicationId: string;
  internshipId: string;
  internshipTitle: string | null;
  status: CompanyApplicationStatus;
  appliedAt: string;
  updatedAt: string;
  /** Null only if the underlying intern profile can no longer be resolved. */
  applicant: CompanyApplicationApplicant | null;
  coverLetter: string | null;
  linkedinUrl: string | null;
  portfolioUrl: string | null;
  cv: CompanyApplicationCvSnapshot;
  answers: CompanyApplicationAnswer[];
};

/** Newest application first — same ordering rule as the backend's own default, never re-sort client-side. */
export function getCompanyInternshipApplications(
  token: string,
  internshipId: string,
): Promise<CompanyApplicationListItem[]> {
  return apiGet<CompanyApplicationListItem[]>(`/company/internships/${internshipId}/applications`, { token });
}

/** Full detail — including applicant info, CV snapshot metadata, and answer snapshots — for
 *  one application to one of the company's own internships. 404s if the internship or
 *  application doesn't belong to the authenticated company. */
export function getCompanyApplicationDetail(
  token: string,
  internshipId: string,
  applicationId: string,
): Promise<CompanyApplicationDetail> {
  return apiGet<CompanyApplicationDetail>(
    `/company/internships/${internshipId}/applications/${applicationId}`,
    { token },
  );
}

/** The only two decisions a company may submit — the backend separately rejects APPLIED and
 *  any other value with a 400. */
export type CompanyApplicationDecision = 'ACCEPTED' | 'REJECTED';

/**
 * Applies the company's accept/reject decision. Throws ApiError with status 409 if the
 * application has already been decided (APPLIED -> ACCEPTED/REJECTED is one-way) — callers
 * should check `error.status === 409` and refresh the application detail to show the real
 * current status rather than assuming their own requested status was ignored.
 */
export function updateCompanyApplicationStatus(
  token: string,
  internshipId: string,
  applicationId: string,
  status: CompanyApplicationDecision,
): Promise<CompanyApplicationDetail> {
  return apiPatch<CompanyApplicationDetail>(
    `/company/internships/${internshipId}/applications/${applicationId}/status`,
    { status },
    { token },
  );
}

/**
 * Downloads the APPLICATION's own immutable CV snapshot (never the intern's current profile
 * CV — the backend endpoint itself enforces that distinction) to a local cache file, using
 * expo-file-system's authenticated download (same File-based networking primitive already
 * used by uploadInternCv) so the bearer token never leaves this module as a bare query param
 * or public URL. The backend never exposes a storageKey — this only ever talks to the
 * dedicated CV endpoint. Returns the downloaded File; callers can read its `.uri` to open or
 * share it (see the applicant detail screen's "View CV" action).
 */
export async function downloadCompanyApplicationCv(
  token: string,
  internshipId: string,
  applicationId: string,
  fileName: string,
): Promise<File> {
  const url = `${getBaseUrl()}/company/internships/${internshipId}/applications/${applicationId}/cv`;
  const destination = new File(Paths.cache, `application-cv-${applicationId}-${fileName}`);

  try {
    return await File.downloadFileAsync(url, destination, {
      headers: { Authorization: `Bearer ${token}` },
      idempotent: true,
    });
  } catch {
    throw new NetworkError('Unable to download this CV. Please try again.');
  }
}

/**
 * An internship as seen by the authenticated INTERN's personalized feed/detail view.
 * Includes the same core internship fields as CompanyInternship plus backend-computed,
 * explainable relevance facts. The relevance numbers are never recalculated client-side —
 * they are used exactly as returned.
 */
export type InternInternship = {
  companyLogoUrl: string | null;
  id: string;
  companyName: string;
  title: string;
  description: string;
  location: string;
  workMode: InternshipWorkMode;
  applicationDeadline: string;
  startDate: string | null;
  durationMonths: number | null;
  status: InternshipStatus;
  skills: InternProfileSkill[];
  targetMajors: string[];
  /** Eligibility requirement only — does not contribute to relevancePercentage. */
  minimumAcademicYear: number | null;
  /**
   * University/major restrictions (V48) — distinct from targetMajors (feed-scoring only) and
   * minimumAcademicYear. Unlike those, an ineligible student still sees this internship in the
   * feed/detail/favorites; `eligible`/`ineligibilityReason` below say whether THIS student can
   * actually submit an application, computed server-side from the student's own profile.
   */
  allowedUniversities: string[];
  allowedMajors: string[];
  eligible: boolean;
  /** Present only when eligible is false — a human-readable reason to show before applying. */
  ineligibilityReason?: string | null;
  applicationMethod: ApplicationMethod;
  /** Always null for INTERNAL; a validated http(s) URL for EXTERNAL. */
  externalApplicationUrl: string | null;
  relevancePercentage: number;
  matchedSkillCount: number;
  totalRequiredSkillCount: number;
  matchedSkills: InternProfileSkill[];
  majorMatch: boolean;
  favorited: boolean;
  createdAt: string;
  updatedAt: string;
};

/**
 * Personalized feed, already sorted by relevance by the backend — never re-sort client-side.
 * `search` is optional free text matched server-side against title, location, company name,
 * and required skills (case-insensitive, trimmed, partial match) — the same eligibility rules
 * (OPEN, not expired, academic-year, company-approved) apply whether searching or not. Omitted
 * or blank behaves exactly like calling without a query at all.
 */
export function getInternInternships(token: string, search?: string): Promise<InternInternship[]> {
  const trimmedSearch = search?.trim();
  const query = trimmedSearch ? `?search=${encodeURIComponent(trimmedSearch)}` : '';
  return apiGet<InternInternship[]>(`/intern/internships${query}`, { token });
}

export function getInternInternship(token: string, internshipId: string): Promise<InternInternship> {
  return apiGet<InternInternship>(`/intern/internships/${internshipId}`, { token });
}

/** Saved internships, newest save first, using the same visibility/eligibility rules as the feed. */
export function getFavoriteInternships(token: string): Promise<InternInternship[]> {
  return apiGet<InternInternship[]>('/intern/favorites', { token });
}

/** Idempotently saves an internship for the authenticated intern. */
export function favoriteInternship(token: string, internshipId: string): Promise<void> {
  return apiPost<void>(`/intern/favorites/${internshipId}`, undefined, { token });
}

/** Idempotently removes an internship from the authenticated intern's saved list. */
export function unfavoriteInternship(token: string, internshipId: string): Promise<void> {
  return apiDelete<void>(`/intern/favorites/${internshipId}`, { token });
}

export type InternApplicationStatus = 'APPLIED' | 'ACCEPTED' | 'REJECTED';

export type InternApplicationAnswer = {
  questionId: string;
  questionText: string;
  questionType: ApplicationQuestionType;
  required: boolean;
  displayOrder: number;
  answer: string;
  /** The selected option's id, for a MULTIPLE_CHOICE answer only — null for SHORT_TEXT/
   *  LONG_TEXT. */
  selectedOptionId: string | null;
};

/**
 * One of the authenticated INTERN's own internal Pathora applications. companyName/
 * internshipTitle may be null if the underlying internship can no longer be resolved.
 * answers is empty on the compact list endpoint — only the single-application GET
 * populates it.
 */
export type InternApplication = {
  companyLogoUrl: string | null;
  applicationId: string;
  internshipId: string;
  internshipTitle: string | null;
  companyName: string | null;
  status: InternApplicationStatus;
  coverLetter: string | null;
  linkedinUrl: string | null;
  portfolioUrl: string | null;
  cvFileName: string;
  appliedAt: string;
  updatedAt: string;
  answers: InternApplicationAnswer[];
  /** This applicant's own current choice for this application only — see
   *  InternshipApplicationSubmitPayload.aiAnalysisConsent and withdrawAiAnalysisConsent. */
  aiAnalysisConsent: boolean;
};

/** Most recently applied first — never re-sort client-side. */
export function getInternApplications(token: string): Promise<InternApplication[]> {
  return apiGet<InternApplication[]>('/intern/applications', { token });
}

/** Full detail — including the answers snapshot — for one of the intern's own applications. */
export function getInternApplication(token: string, applicationId: string): Promise<InternApplication> {
  return apiGet<InternApplication>(`/intern/applications/${applicationId}`, { token });
}

/**
 * Withdraws a previously granted AI-analysis consent for this specific application. Takes
 * effect immediately server-side for any future "Analyze with AI" request a recruiter makes —
 * it does not and cannot undo an AI suggestion a recruiter may already have seen on screen
 * before this call (PATH never stores AI suggestions server-side in the first place). Safe to
 * call even when consent was never granted — it simply leaves it withdrawn.
 */
export function withdrawAiAnalysisConsent(token: string, applicationId: string): Promise<InternApplication> {
  return apiDelete<InternApplication>(`/intern/applications/${applicationId}/ai-analysis-consent`, { token });
}

/**
 * The INTERNAL internship's company-configured application questions, in the same
 * displayOrder/createdAt order the company management screen shows them in — render exactly
 * as returned, never reordered or hardcoded client-side.
 */
export function getInternApplicationQuestions(
  token: string,
  internshipId: string,
): Promise<ApplicationQuestion[]> {
  return apiGet<ApplicationQuestion[]>(`/intern/internships/${internshipId}/application-questions`, { token });
}

export type InternshipApplicationAnswerSubmission = {
  questionId: string;
  /** SHORT_TEXT/LONG_TEXT answer text. Omit for a MULTIPLE_CHOICE question — use optionId. */
  answer?: string;
  /** The selected option id, for a MULTIPLE_CHOICE question only. */
  optionId?: string;
};

/**
 * The internal Pathora application form. Deliberately carries no status/userId/
 * internProfileId/internshipId/question metadata — identity and internship come from the
 * authenticated token and the path, and every answer's question text/type/required/order is
 * owned and snapshotted by the backend from its own question records, never sent by the client.
 */
export type InternshipApplicationSubmitPayload = {
  coverLetter?: string;
  linkedinUrl?: string;
  portfolioUrl?: string;
  answers?: InternshipApplicationAnswerSubmission[];
  /**
   * Explicit, optional authorization for AI-assisted (third-party, Anthropic) analysis of
   * THIS application's CV if a company later requests it. Omitted/false is treated the same
   * way — never assumed, never required to apply or to receive deterministic ATS screening.
   * Can only be GRANTED here, at submission time; once granted it can later be withdrawn (but
   * not re-granted) via withdrawAiAnalysisConsent below. A later application has its own
   * separate choice.
   */
  aiAnalysisConsent?: boolean;
};

export function submitInternshipApplication(
  token: string,
  internshipId: string,
  payload: InternshipApplicationSubmitPayload,
): Promise<InternApplication> {
  return apiPost<InternApplication>(`/intern/internships/${internshipId}/applications`, payload, { token });
}

// ===== Smart ATS (Stage 3/4) — company-side screening rubric + explainable screening =====
//
// Mirrors company-web's own lib/api.ts additions field-for-field (same backend DTOs,
// com.internplatform.screening). A reusable "screening profile" template library is
// deliberately NOT ported to mobile in this pass — only internship-level rubric creation
// (always "start empty" here; a profile-seeded draft stays a company-web-only convenience).
// Requirement editing on mobile is intentionally simpler than web: add/delete only, type +
// skill-or-label + weight (no evidence-strength/source restriction picker) — a disclosed
// scope reduction for a small screen, not a broken state; omitted fields simply mean "no
// restriction," a valid configuration the backend already supports.

export type RequirementType = 'REQUIRED' | 'PREFERRED' | 'BONUS';
export type EvidenceSource =
  | 'SKILLS_LIST' | 'PROJECT' | 'WORK_EXPERIENCE' | 'INTERNSHIP'
  | 'COURSEWORK' | 'CERTIFICATION' | 'RESEARCH' | 'UNKNOWN';
export type EvidenceStrength = 'STRONG' | 'MODERATE' | 'WEAK';

export type ScreeningRequirement = {
  id: string;
  requirementType: RequirementType;
  skillId: string | null;
  skillName: string | null;
  label: string | null;
  weight: number;
  minimumEvidenceStrength: EvidenceStrength | null;
  acceptedEvidenceSources: EvidenceSource[];
  recruiterNotes: string | null;
  displayOrder: number;
};

export type ScreeningRequirementCreatePayload = {
  requirementType: RequirementType;
  skillId?: string;
  label?: string;
  weight: number;
  displayOrder: number;
};

export type RubricStatus = 'DRAFT' | 'ACTIVE' | 'ARCHIVED';

export type InternshipRubric = {
  id: string;
  internshipId: string;
  screeningProfileId: string | null;
  version: number;
  status: RubricStatus;
  requirements: ScreeningRequirement[];
  createdAt: string;
  updatedAt: string;
  activatedAt: string | null;
};

/** Every version ever created, newest first. An internship with no rubric configured yet
 *  returns an empty array (never 404). */
export function listRubricVersions(token: string, internshipId: string): Promise<InternshipRubric[]> {
  return apiGet<InternshipRubric[]>(`/company/internships/${internshipId}/rubric/versions`, { token });
}

/** Always starts an empty draft on mobile (no screeningProfileId) — see the note above. Throws
 *  ApiError with status 409 if a draft already exists. */
export function createRubricDraft(token: string, internshipId: string): Promise<InternshipRubric> {
  return apiPost<InternshipRubric>(
    `/company/internships/${internshipId}/rubric`,
    { screeningProfileId: null },
    { token },
  );
}

export function discardRubricDraft(token: string, internshipId: string): Promise<void> {
  return apiDelete<void>(`/company/internships/${internshipId}/rubric`, { token });
}

/** Throws ApiError with status 400 if the draft has zero requirements. */
export function activateRubricDraft(token: string, internshipId: string): Promise<InternshipRubric> {
  return apiPost<InternshipRubric>(`/company/internships/${internshipId}/rubric/activate`, undefined, { token });
}

/** Starts a new draft by copying the current ACTIVE (or latest) version — the only way to
 *  change an ACTIVE rubric, which otherwise stays frozen. */
export function duplicateRubric(token: string, internshipId: string): Promise<InternshipRubric> {
  return apiPost<InternshipRubric>(`/company/internships/${internshipId}/rubric/duplicate`, undefined, { token });
}

/** Throws ApiError with status 409 if the current rubric is not a DRAFT. */
export function addRubricRequirement(
  token: string,
  internshipId: string,
  payload: ScreeningRequirementCreatePayload,
): Promise<ScreeningRequirement> {
  return apiPost<ScreeningRequirement>(`/company/internships/${internshipId}/rubric/requirements`, payload, { token });
}

export function deleteRubricRequirement(token: string, internshipId: string, requirementId: string): Promise<void> {
  return apiDelete<void>(`/company/internships/${internshipId}/rubric/requirements/${requirementId}`, { token });
}

/** The shared skill catalog. Lives under /intern/skills but is explicitly carved out for
 *  COMPANY access too in SecurityConfig — the same endpoint company-web's getSkillCatalog
 *  calls, just under this app's existing token-passing convention. */
export function getCompanySkillCatalog(token: string): Promise<InternProfileSkill[]> {
  return apiGet<InternProfileSkill[]>('/intern/skills', { token });
}

export type ScreeningOutcome = 'MATCHED' | 'NOT_EVIDENCED' | 'INSUFFICIENT_EVIDENCE' | 'NEEDS_REVIEW';

export type ScreeningResultItem = {
  requirementId: string;
  requirementType: RequirementType;
  skillId: string | null;
  skillName: string | null;
  label: string | null;
  weight: number;
  result: ScreeningOutcome;
  evidenceSource: EvidenceSource | null;
  evidenceStrength: EvidenceStrength | null;
  textReference: string | null;
  reasoning: string;
};

/** weightedCoveragePercentage is a transparent, deterministic ratio — never a probability or
 *  prediction of hiring success; never render it as one. */
export type ScreeningReport = {
  id: string;
  internshipId: string;
  applicationId: string;
  internshipRubricId: string;
  rubricVersion: number;
  evaluatedAt: string;
  algorithmVersion: string;
  cvTextUnavailable: boolean;
  needsReview: boolean;
  totalRequiredCount: number;
  matchedRequiredCount: number;
  totalPreferredCount: number;
  matchedPreferredCount: number;
  totalBonusCount: number;
  matchedBonusCount: number;
  weightedCoveragePercentage: number;
  results: ScreeningResultItem[];
};

/** Always computes and stores a NEW report — re-screening never overwrites an earlier one.
 *  Throws ApiError with status 409 if the internship has no ACTIVE rubric. */
export function screenApplicant(token: string, internshipId: string, applicationId: string): Promise<ScreeningReport> {
  return apiPost<ScreeningReport>(
    `/company/internships/${internshipId}/applications/${applicationId}/screening-reports`,
    undefined,
    { token },
  );
}

/** Throws ApiError with status 404 if this application has never been screened. */
export function getLatestScreeningReport(
  token: string,
  internshipId: string,
  applicationId: string,
): Promise<ScreeningReport> {
  return apiGet<ScreeningReport>(
    `/company/internships/${internshipId}/applications/${applicationId}/screening-reports/latest`,
    { token },
  );
}

// ===== Stage 5B Phase C1: optional AI assistance (disabled by default on the backend) =====
//
// Both endpoints always return HTTP 200 with a structured `completed` flag — never a 4xx/5xx
// for "AI isn't available right now." Neither endpoint ever creates/activates a rubric or
// writes to any ScreeningReport. Nothing here sends raw CV text from the app: the backend
// re-reads the frozen snapshot itself from (internshipId, applicationId, reportId) alone.

export type AiEvidenceSuggestion = {
  requirementId: string;
  requirementType: RequirementType;
  skillId: string | null;
  skillName: string | null;
  label: string | null;
  weight: number;
  excerptQuote: string;
  strength: EvidenceStrength | null;
  uncertain: boolean;
  explanation: string;
};

export type AiEvidenceAnalysisResponse = {
  completed: boolean;
  screeningReportId: string;
  internshipRubricId: string;
  rubricVersion: number;
  suggestions: AiEvidenceSuggestion[];
  unavailableReason: string | null;
};

export function analyzeEvidenceWithAi(
  token: string,
  internshipId: string,
  applicationId: string,
  reportId: string,
): Promise<AiEvidenceAnalysisResponse> {
  return apiPost<AiEvidenceAnalysisResponse>(
    `/company/internships/${internshipId}/applications/${applicationId}/screening-reports/${reportId}/ai-evidence-analysis`,
    undefined,
    { token },
  );
}

export type AiSuggestedRequirement = {
  requirementType: RequirementType;
  resolvedSkillId: string | null;
  resolvedSkillName: string | null;
  label: string;
  suggestedWeight: number | null;
  suggestedAcceptedEvidenceSources: EvidenceSource[];
  suggestedMinimumEvidenceStrength: EvidenceStrength | null;
  skillResolved: boolean;
};

export type AiRubricDraftResponse = {
  completed: boolean;
  suggestedRequirements: AiSuggestedRequirement[];
  unavailableReason: string | null;
};

/** instructionsText: 10–2000 characters (English or Arabic) — the backend rejects anything
 *  outside that range with a 400. Never creates, edits, or activates any rubric. */
export function draftRubricWithAi(
  token: string,
  internshipId: string,
  instructionsText: string,
): Promise<AiRubricDraftResponse> {
  return apiPost<AiRubricDraftResponse>(
    `/company/internships/${internshipId}/rubric/ai-draft`,
    { instructionsText },
    { token },
  );
}

// ===== Recruitment pipeline stage tracking (existing com.internplatform.ats.candidate
// backend, newly wired here) =====
//
// A candidate's pipeline stage is entirely independent of CompanyApplicationStatus (APPLIED/
// ACCEPTED/REJECTED) — see CandidateStageResponse's own backend javadoc. "Advance" only ever
// moves along THIS internship's own already-assigned, persisted stage list (never a hardcoded
// sequence). Accept/Reject continue to use updateCompanyApplicationStatus above, unchanged.

export type StageSummary = {
  id: string;
  name: string;
  position: number;
};

/** Mirrors the backend's CandidateStageResponse. All pipeline/stage fields are null together
 *  when this application isn't tracked — no pipeline assigned to its internship, or it was
 *  already decided before any pipeline existed. Never guess a stage when these are null. */
export type CandidateStage = {
  applicationId: string;
  applicationStatus: CompanyApplicationStatus;
  pipelineId: string | null;
  pipelineName: string | null;
  stages: StageSummary[] | null;
  currentStageId: string | null;
  currentStageName: string | null;
  enteredCurrentStageAt: string | null;
  /** Null when untracked, or already at the pipeline's final stage. */
  nextStageId: string | null;
  nextStageName: string | null;
};

export type StageEventKind = 'ENTERED' | 'MOVED';

export type StageEvent = {
  id: string;
  fromStageId: string | null;
  fromStageName: string | null;
  toStageId: string;
  toStageName: string;
  eventKind: StageEventKind;
  actorMemberId: string | null;
  occurredAt: string;
};

export function getCandidateStage(token: string, applicationId: string): Promise<CandidateStage> {
  return apiGet<CandidateStage>(`/company/ats/applications/${applicationId}`, { token });
}

/** Oldest first — the backend's own ordering contract. */
export function getCandidateHistory(token: string, applicationId: string): Promise<StageEvent[]> {
  return apiGet<StageEvent[]>(`/company/ats/applications/${applicationId}/history`, { token });
}

/**
 * Moves this application to the next stage in its internship's pipeline, using the pipeline's
 * own persisted stage order. Throws ApiError with status 409 if: already decided (ACCEPTED/
 * REJECTED — rejected applicants can never advance), not tracked in any pipeline, or already
 * at the final stage. Throws 404 for an application that doesn't exist or isn't this
 * company's.
 */
export function advanceApplicationStage(token: string, applicationId: string): Promise<CandidateStage> {
  return apiPost<CandidateStage>(`/company/ats/applications/${applicationId}/advance`, undefined, { token });
}

// ===== PATH Plus: subscription/entitlement =====

/** status is null when the user has never had any subscription row at all (vs. one that has
 *  lapsed) — use this to tell "Try PATH Plus" apart from "Your PATH Plus has ended" in the UI. */
export type SubscriptionStatus = 'ACTIVE' | 'GRACE' | 'EXPIRED' | 'REVOKED';

export type EntitlementContext = {
  active: boolean;
  status: SubscriptionStatus | null;
  currentPeriodEnd: string | null;
  gracePeriodEnd: string | null;
};

export function getSubscriptionStatus(token: string): Promise<EntitlementContext> {
  return apiGet<EntitlementContext>('/intern/subscriptions/status', { token });
}

/** Re-syncs entitlement state against the platform-specific receipt already on file for this
 *  original transaction (e.g. after returning from the App Store purchase sheet, or a pull-to-
 *  refresh on the paywall). Does not itself initiate a purchase — see the IAP library
 *  integration, planned as its own separate commit. */
export function syncSubscription(token: string, originalTransactionId: string): Promise<EntitlementContext> {
  return apiPost<EntitlementContext>('/intern/subscriptions/sync', { originalTransactionId }, { token });
}

/** Mirrors the backend's PurchaseConfirmationOutcome. ENTITLED means the transaction verified
 *  and is unambiguously this account's own — check `entitlement.active` for whether access is
 *  actually currently granted (see ApplePurchaseConfirmationService's own doc for why those are
 *  distinct: e.g. replaying your own already-revoked transaction is still ENTITLED, just not
 *  active). OWNERSHIP_CONFLICT means this transaction could not be safely attributed to the
 *  calling account at all (wrong/missing appAccountToken, or already claimed by another
 *  account) — never retried automatically. */
export type PurchaseConfirmationOutcome = 'ENTITLED' | 'OWNERSHIP_CONFLICT';

export type ApplePurchaseConfirmationResponse = {
  outcome: PurchaseConfirmationOutcome;
  entitlement: EntitlementContext | null;
  message: string | null;
};

/** Called immediately after expo-iap resolves a StoreKit 2 purchase/restore — see
 *  ApplePurchaseConfirmationService on the backend. signedTransactionInfo is the purchase's own
 *  `purchaseToken` field (expo-iap's unified name for the iOS JWS). */
export function confirmApplePurchase(
  token: string,
  signedTransactionInfo: string,
): Promise<ApplePurchaseConfirmationResponse> {
  return apiPost<ApplePurchaseConfirmationResponse>(
    '/intern/subscriptions/confirm-purchase',
    { signedTransactionInfo },
    { token },
  );
}

// ===== PATH Plus: PATH Connect (student side) =====
// Browsing the directory is free for everyone; only submitting a request is Plus-gated (the
// backend returns 402 — see isPaymentRequiredError below).

export type RepresentativeDirectoryEntry = {
  representativeId: string;
  companyProfileId: string;
  companyName: string;
  displayName: string;
  title: string | null;
  bio: string | null;
};

export function listConnectDirectory(token: string): Promise<RepresentativeDirectoryEntry[]> {
  return apiGet<RepresentativeDirectoryEntry[]>('/intern/path-connect/representatives', { token });
}

export function getConnectDirectoryEntry(token: string, representativeId: string): Promise<RepresentativeDirectoryEntry> {
  return apiGet<RepresentativeDirectoryEntry>(`/intern/path-connect/representatives/${representativeId}`, { token });
}

export type ConnectRequestStatus = 'PENDING' | 'ACCEPTED' | 'DECLINED' | 'EXPIRED' | 'WITHDRAWN';

export type ConnectRequest = {
  id: string;
  representativeId: string;
  representativeDisplayName: string;
  companyName: string;
  status: ConnectRequestStatus;
  message: string;
  responseMessage: string | null;
  respondedAt: string | null;
  createdAt: string;
};

export function createConnectRequest(
  token: string,
  payload: { representativeId: string; message: string },
): Promise<ConnectRequest> {
  return apiPost<ConnectRequest>('/intern/path-connect/requests', payload, { token });
}

export function listMyConnectRequests(token: string): Promise<ConnectRequest[]> {
  return apiGet<ConnectRequest[]>('/intern/path-connect/requests', { token });
}

export function withdrawConnectRequest(token: string, requestId: string): Promise<ConnectRequest> {
  return apiPatch<ConnectRequest>(`/intern/path-connect/requests/${requestId}/withdraw`, undefined, { token });
}

export type ReportReason = 'INAPPROPRIATE_CONTENT' | 'HARASSMENT' | 'SPAM' | 'OTHER';

export type ConnectReport = {
  id: string;
  representativeId: string;
  reason: ReportReason;
  status: 'OPEN' | 'REVIEWED' | 'DISMISSED';
  createdAt: string;
};

export function reportRepresentative(
  token: string,
  payload: { representativeId: string; requestId?: string; reason: ReportReason; details?: string },
): Promise<ConnectReport> {
  return apiPost<ConnectReport>('/intern/path-connect/reports', payload, { token });
}

export function blockRepresentative(token: string, representativeId: string): Promise<void> {
  return apiPost<void>('/intern/path-connect/blocks', { representativeId }, { token });
}

export type BlockedRepresentative = {
  representativeId: string;
  companyName: string;
  displayName: string;
  createdAt: string;
};

export function listBlockedRepresentatives(token: string): Promise<BlockedRepresentative[]> {
  return apiGet<BlockedRepresentative[]>('/intern/path-connect/blocks', { token });
}

export function unblockRepresentative(token: string, representativeId: string): Promise<void> {
  return apiDelete<void>(`/intern/path-connect/blocks/${representativeId}`, { token });
}

// ===== Interview Feedback (intern side) =====
// Free for every intern — published-only; never includes the company's internal notes/rating.

export type InternCandidateFeedback = {
  sessionId: string;
  strengths: string | null;
  growthAreas: string | null;
  summary: string | null;
  publishedAt: string;
};

export function listPublishedInterviewFeedback(token: string, applicationId: string): Promise<InternCandidateFeedback[]> {
  return apiGet<InternCandidateFeedback[]>(`/intern/applications/${applicationId}/interview-feedback`, { token });
}

// ===== PATH Plus: CV Intelligence / Internship Fit / Skill-Gap Roadmap =====
// Every function below is Plus-gated server-side (402 Payment Required when inactive) — see
// isPaymentRequiredError.

export type SkillInsight = {
  skillId: string;
  skillName: string;
  strength: EvidenceStrength | null;
  evidenceExcerpt: string | null;
};

export type CvAnalysisResult = {
  strongSkills: SkillInsight[];
  areasToStrengthen: SkillInsight[];
  summary: string;
};

export function getCvAnalysis(token: string): Promise<CvAnalysisResult> {
  return apiGet<CvAnalysisResult>('/intern/plus/cv-analysis', { token });
}

export type MatchedSkill = { skillId: string; skillName: string };

export type InternshipFitResult = {
  fitScore: number;
  matchedSkills: MatchedSkill[];
  missingSkills: MatchedSkill[];
  summary: string;
};

export function getInternshipFit(token: string, internshipId: string): Promise<InternshipFitResult> {
  return apiGet<InternshipFitResult>(`/intern/plus/internship-fit/${internshipId}`, { token });
}

export type RoadmapSourceType = 'CV_GAP' | 'INTERVIEW_FEEDBACK' | 'INTERNSHIP_FIT';
export type RoadmapItemStatus = 'TODO' | 'IN_PROGRESS' | 'DONE' | 'DISMISSED';

export type RoadmapItem = {
  id: string;
  skillId: string | null;
  title: string;
  description: string | null;
  sourceType: RoadmapSourceType;
  sourceReferenceId: string | null;
  status: RoadmapItemStatus;
  createdAt: string;
};

export function listRoadmapItems(token: string): Promise<RoadmapItem[]> {
  return apiGet<RoadmapItem[]>('/intern/plus/roadmap', { token });
}

export function updateRoadmapItemStatus(token: string, itemId: string, status: RoadmapItemStatus): Promise<RoadmapItem> {
  return apiPatch<RoadmapItem>(`/intern/plus/roadmap/${itemId}`, { status }, { token });
}

/** True for any PATH Plus-gated endpoint's rejection of an inactive subscription (402 Payment
 *  Required — see EntitlementService.requireActive on the backend). Screens use this to show
 *  the shared paywall prompt instead of a generic error state. */
export function isPaymentRequiredError(err: unknown): boolean {
  return err instanceof ApiError && err.status === 402;
}
