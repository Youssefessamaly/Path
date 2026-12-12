/**
 * Small centralized API client for the Pathora backend, mirroring the mobile app's own
 * mobile/src/lib/api.ts pattern. Every request goes through `request()` below — never scatter
 * raw fetch calls across components. Never log a password, the JWT, or the Authorization
 * header anywhere in this module.
 */

import { clearStoredToken, getStoredToken } from './token'

// VITE_API_BASE_URL is public browser configuration, never a secret (see admin-web/.env.example
// and README). Empty/unset -> relative /api/v1, so dev traffic flows through the Vite proxy in
// vite.config.ts straight to the backend with no CORS setup needed. Configured -> that absolute
// base is used as-is (e.g. a future https://api.pathora.com/api/v1 in production).
const configuredBase = import.meta.env.VITE_API_BASE_URL?.trim()
const API_BASE_URL = configuredBase ? configuredBase.replace(/\/+$/, '') : '/api/v1'

export class ApiError extends Error {
  status: number

  constructor(status: number, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

export class NetworkError extends Error {
  constructor(message = 'Unable to reach the server. Check your connection and try again.') {
    super(message)
    this.name = 'NetworkError'
  }
}

type UnauthorizedHandler = () => void

let unauthorizedHandler: UnauthorizedHandler | null = null

/** AuthProvider registers itself here on mount so a 401 from ANY request — not just a
 *  deliberate logout — clears the session and bounces the admin back to /login. */
export function registerUnauthorizedHandler(handler: UnauthorizedHandler | null): void {
  unauthorizedHandler = handler
}

function friendlyMessageForStatus(status: number): string {
  switch (status) {
    case 400:
      return 'That request was not valid. Please check the details and try again.'
    case 401:
      return 'Your session has expired. Please log in again.'
    case 403:
      return 'You do not have permission to do that.'
    case 404:
      return 'That could not be found.'
    case 409:
      return 'This company request has already been reviewed.'
    default:
      return status >= 500
        ? 'Something went wrong on our end. Please try again later.'
        : 'Something went wrong. Please try again.'
  }
}

type Method = 'GET' | 'POST' | 'PATCH'

async function request<TResponse>(method: Method, path: string, body?: unknown): Promise<TResponse> {
  const token = getStoredToken()
  const headers: Record<string, string> = { Accept: 'application/json' }
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }
  if (token) {
    headers.Authorization = `Bearer ${token}`
  }

  let response: Response
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    throw new NetworkError()
  }

  if (!response.ok) {
    if (response.status === 401) {
      // A stale/invalid/expired token can never be partially trusted — drop it and let the
      // app fall back to the login screen, regardless of which request happened to fail.
      clearStoredToken()
      unauthorizedHandler?.()
    }
    throw new ApiError(response.status, friendlyMessageForStatus(response.status))
  }

  const text = await response.text()
  if (!text) {
    return undefined as TResponse
  }

  try {
    return JSON.parse(text) as TResponse
  } catch {
    throw new ApiError(response.status, 'Received an unexpected response from the server.')
  }
}

export type Role = 'INTERN' | 'COMPANY' | 'ADMIN'

export type LoginPayload = {
  email: string
  password: string
}

/** Mirrors the backend's LoginResponse exactly (com.internplatform.auth.LoginResponse). */
export type LoginResponse = {
  accessToken: string
  tokenType: string
  userId: string
  email: string
  role: Role
}

/** Mirrors the backend's CurrentUserResponse (GET /auth/me) — any authenticated role may call
 *  it; used here purely to re-validate a stored token (and its role) on page reload. */
export type CurrentUserResponse = {
  userId: string
  email: string
  role: Role
}

export function login(payload: LoginPayload): Promise<LoginResponse> {
  return request<LoginResponse>('POST', '/auth/login', payload)
}

export function getCurrentUser(): Promise<CurrentUserResponse> {
  return request<CurrentUserResponse>('GET', '/auth/me')
}

export type ApprovalStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'SUSPENDED'

/** Mirrors the backend's AdminCompanyRequestResponse exactly
 *  (com.internplatform.admin.AdminCompanyRequestResponse) — field for field, nothing invented.
 *  Every business field is nullable because CompanyProfile's own columns are nullable until
 *  the company finishes onboarding; a PENDING request may well still have several of these
 *  unset. */
export type AdminCompanyRequest = {
  companyProfileId: string
  userId: string
  companyName: string | null
  email: string | null
  industry: string | null
  companySize: string | null
  location: string | null
  website: string | null
  description: string | null
  contactName: string | null
  contactPhone: string | null
  onboardingCompleted: boolean
  approvalStatus: ApprovalStatus
  requestedAt: string
  reviewedAt: string | null
}

/** Omitting `status` matches the backend default (GET /admin/company-requests with no query
 *  param) — the review queue, i.e. PENDING. */
export function getCompanyRequests(status?: ApprovalStatus): Promise<AdminCompanyRequest[]> {
  const query = status ? `?status=${status}` : ''
  return request<AdminCompanyRequest[]>('GET', `/admin/company-requests${query}`)
}

export function getCompanyRequest(companyId: string): Promise<AdminCompanyRequest> {
  return request<AdminCompanyRequest>('GET', `/admin/company-requests/${companyId}`)
}

/** The only two decisions an admin may submit — the backend separately rejects PENDING and any
 *  other value with a 400 (see AdminCompanyRequestStatusUpdateRequest). */
export type CompanyDecision = 'APPROVED' | 'REJECTED'

/** Throws ApiError with status 409 if the request was already decided (by this admin or
 *  another) — callers should check `error.status === 409`, refetch the detail, and show the
 *  real current status rather than retrying. */
export function decideCompanyRequest(
  companyId: string,
  status: CompanyDecision,
): Promise<AdminCompanyRequest> {
  return request<AdminCompanyRequest>('PATCH', `/admin/company-requests/${companyId}/status`, { status })
}

// ===== Shared pagination =====

/** Mirrors Spring Data's Page<T> JSON shape exactly — every paginated admin endpoint returns
 *  this. Only the fields this app actually reads are declared. */
export type Page<T> = {
  content: T[]
  totalElements: number
  totalPages: number
  number: number
  size: number
}

function buildQuery(params: Record<string, string | number | boolean | undefined | null>): string {
  const entries = Object.entries(params).filter(([, value]) => value !== undefined && value !== null && value !== '')
  if (entries.length === 0) {
    return ''
  }
  const search = new URLSearchParams()
  for (const [key, value] of entries) {
    search.set(key, String(value))
  }
  return `?${search.toString()}`
}

// ===== Overview (dashboard) =====

export type AdminOverview = {
  timeRangeDays: number
  totalUsers: number
  totalInterns: number
  totalCompanies: number
  totalInternships: number
  activeInternships: number
  closedInternships: number
  totalApplications: number
  acceptedApplications: number
  rejectedApplications: number
  pendingApplications: number
  recentRegistrations: number
  recentInternshipPostings: number
  recentApplications: number
  pendingCompanyApprovals: number
  internshipsPastDeadlineStillOpen: number
  recentUserList: { id: string; email: string; role: Role; createdAt: string }[]
  recentInternshipList: {
    id: string
    title: string
    companyName: string | null
    status: 'OPEN' | 'CLOSED'
    createdAt: string
  }[]
  recentApplicationList: {
    id: string
    internshipTitle: string | null
    companyName: string | null
    status: 'APPLIED' | 'ACCEPTED' | 'REJECTED'
    appliedAt: string
  }[]
}

export function getOverview(days = 30): Promise<AdminOverview> {
  return request<AdminOverview>('GET', `/admin/overview${buildQuery({ days })}`)
}

// ===== Users =====

export type AdminUserListItem = {
  id: string
  email: string
  role: Role
  enabled: boolean
  createdAt: string
}

export type AdminUserDetail = {
  id: string
  email: string
  role: Role
  enabled: boolean
  createdAt: string
  updatedAt: string
  internProfile: {
    id: string
    firstName: string | null
    lastName: string | null
    phoneNumber: string | null
    institutionName: string | null
    academicLevel: string | null
    major: string | null
  } | null
  companyProfile: {
    id: string
    companyName: string | null
    industry: string | null
    approvalStatus: ApprovalStatus
    onboardingCompleted: boolean
  } | null
}

export type ListUsersParams = {
  role?: Role
  enabled?: boolean
  search?: string
  page?: number
  size?: number
}

export function listUsers(params: ListUsersParams = {}): Promise<Page<AdminUserListItem>> {
  return request<Page<AdminUserListItem>>('GET', `/admin/users${buildQuery(params)}`)
}

export function getUser(userId: string): Promise<AdminUserDetail> {
  return request<AdminUserDetail>('GET', `/admin/users/${userId}`)
}

export function updateUserStatus(userId: string, enabled: boolean): Promise<AdminUserDetail> {
  return request<AdminUserDetail>('PATCH', `/admin/users/${userId}/status`, { enabled })
}

// ===== Companies (full roster — distinct from the PENDING-only review queue above) =====

export type AdminCompanyListItem = {
  companyProfileId: string
  userId: string
  companyName: string | null
  email: string | null
  industry: string | null
  approvalStatus: ApprovalStatus
  onboardingCompleted: boolean
  createdAt: string
}

export type AdminCompanyDetail = {
  companyProfileId: string
  userId: string
  companyName: string | null
  email: string | null
  industry: string | null
  companySize: string | null
  location: string | null
  website: string | null
  description: string | null
  contactName: string | null
  contactPhone: string | null
  approvalStatus: ApprovalStatus
  onboardingCompleted: boolean
  onboardingCompletedAt: string | null
  approvalReviewedAt: string | null
  internshipCount: number
  createdAt: string
  updatedAt: string
}

export type AdminInternshipListItem = {
  id: string
  companyProfileId: string
  companyName: string | null
  title: string
  status: 'OPEN' | 'CLOSED'
  applicationDeadline: string
  applicationCount: number
  createdAt: string
}

export type ListCompaniesParams = {
  status?: ApprovalStatus
  search?: string
  page?: number
  size?: number
}

export function listCompanies(params: ListCompaniesParams = {}): Promise<Page<AdminCompanyListItem>> {
  return request<Page<AdminCompanyListItem>>('GET', `/admin/companies${buildQuery(params)}`)
}

export function getCompany(companyProfileId: string): Promise<AdminCompanyDetail> {
  return request<AdminCompanyDetail>('GET', `/admin/companies/${companyProfileId}`)
}

export function getCompanyInternships(
  companyProfileId: string,
  params: { page?: number; size?: number } = {},
): Promise<Page<AdminInternshipListItem>> {
  return request<Page<AdminInternshipListItem>>(
    'GET',
    `/admin/companies/${companyProfileId}/internships${buildQuery(params)}`,
  )
}

/** Only ever APPROVED (reactivate) or SUSPENDED (suspend) — the backend rejects any other value
 *  with 400, and rejects this transition entirely with 409 unless the company is currently the
 *  opposite of what's requested (see AdminCompanyService.setApprovalStatus). A still-PENDING or
 *  REJECTED company must go through decideCompanyRequest above instead. */
export function updateCompanyStatus(
  companyProfileId: string,
  status: 'APPROVED' | 'SUSPENDED',
): Promise<AdminCompanyDetail> {
  return request<AdminCompanyDetail>('PATCH', `/admin/companies/${companyProfileId}/status`, { status })
}

// ===== Audit log =====

export type AdminAuditLogEntry = {
  id: string
  adminUserId: string
  adminEmail: string | null
  action: string
  targetType: string | null
  targetId: string | null
  outcome: 'SUCCESS' | 'FAILURE'
  metadataJson: string | null
  createdAt: string
}

export function listAuditLog(
  params: { targetType?: string; targetId?: string; page?: number; size?: number } = {},
): Promise<Page<AdminAuditLogEntry>> {
  return request<Page<AdminAuditLogEntry>>('GET', `/admin/audit-log${buildQuery(params)}`)
}

// ===== Internships =====

export type AdminInternshipDetail = {
  id: string
  companyProfileId: string
  companyName: string | null
  companyApprovalStatus: ApprovalStatus | null
  title: string
  description: string
  location: string
  workMode: 'ONSITE' | 'HYBRID' | 'REMOTE'
  applicationDeadline: string
  startDate: string | null
  durationMonths: number | null
  status: 'OPEN' | 'CLOSED'
  applicationMethod: 'INTERNAL' | 'EXTERNAL'
  externalApplicationUrl: string | null
  skills: { id: string; name: string }[]
  targetMajors: string[]
  minimumAcademicYear: number | null
  applicationCount: number
  pastDeadlineStillOpen: boolean
  createdAt: string
  updatedAt: string
}

export type ListInternshipsParams = {
  companyProfileId?: string
  status?: 'OPEN' | 'CLOSED'
  search?: string
  page?: number
  size?: number
}

export function listInternships(params: ListInternshipsParams = {}): Promise<Page<AdminInternshipListItem>> {
  return request<Page<AdminInternshipListItem>>('GET', `/admin/internships${buildQuery(params)}`)
}

export function getInternship(internshipId: string): Promise<AdminInternshipDetail> {
  return request<AdminInternshipDetail>('GET', `/admin/internships/${internshipId}`)
}

export function closeInternship(internshipId: string): Promise<AdminInternshipDetail> {
  return request<AdminInternshipDetail>('PATCH', `/admin/internships/${internshipId}/close`)
}

// ===== Applications (read-only — the platform's own company-driven status workflow is never
// overridden from here) =====

export type AdminApplicationListItem = {
  id: string
  internshipId: string
  internshipTitle: string | null
  companyProfileId: string | null
  companyName: string | null
  internProfileId: string
  applicantName: string | null
  applicantEmail: string | null
  status: 'APPLIED' | 'ACCEPTED' | 'REJECTED'
  appliedAt: string
}

export type AdminApplicationDetail = AdminApplicationListItem & {
  coverLetter: string | null
  interestReason: string | null
  linkedinUrl: string | null
  portfolioUrl: string | null
  cvFileName: string | null
  cvUploadedAt: string | null
  aiAnalysisConsent: boolean
  updatedAt: string
}

export type ListApplicationsParams = {
  internshipId?: string
  internProfileId?: string
  status?: 'APPLIED' | 'ACCEPTED' | 'REJECTED'
  page?: number
  size?: number
}

export function listApplications(params: ListApplicationsParams = {}): Promise<Page<AdminApplicationListItem>> {
  return request<Page<AdminApplicationListItem>>('GET', `/admin/applications${buildQuery(params)}`)
}

export function getApplication(applicationId: string): Promise<AdminApplicationDetail> {
  return request<AdminApplicationDetail>('GET', `/admin/applications/${applicationId}`)
}

// ===== Analytics =====

export type AdminAnalytics = {
  timeRangeDays: number
  registrationTrend: { date: string; internCount: number; companyCount: number }[]
  internshipPostingTrend: { date: string; count: number }[]
  applicationTrend: { date: string; count: number }[]
  applicationStatusDistribution: { applied: number; accepted: number; rejected: number }
  mostRequiredSkills: { skillId: string; name: string; internshipCount: number }[]
  topCompaniesByInternships: { companyProfileId: string; companyName: string | null; count: number }[]
  topCompaniesByApplications: { companyProfileId: string; companyName: string | null; count: number }[]
}

export function getAnalytics(days = 30): Promise<AdminAnalytics> {
  return request<AdminAnalytics>('GET', `/admin/analytics${buildQuery({ days })}`)
}

/** A plain <a href> navigation can't carry the Authorization header this app's Bearer-token
 *  session relies on, so the export is fetched as a blob through the same authenticated path
 *  as every other request, and the caller triggers the save itself. */
export async function downloadExportCsv(
  kind: 'users' | 'companies' | 'internships' | 'applications',
  params: Record<string, string | number | boolean | undefined> = {},
): Promise<Blob> {
  const token = getStoredToken()
  const response = await fetch(`${API_BASE_URL}/admin/export/${kind}.csv${buildQuery(params)}`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  if (!response.ok) {
    throw new ApiError(response.status, 'Unable to generate the export. Please try again.')
  }
  return response.blob()
}

// ===== Moderation flags (admin-raised — PATH has no end-user "report" feature today) =====

export type ModerationTargetType = 'USER' | 'COMPANY_PROFILE' | 'INTERNSHIP'
export type ModerationFlagStatus = 'OPEN' | 'RESOLVED'

export type ModerationFlag = {
  id: string
  targetType: ModerationTargetType
  targetId: string
  targetLabel: string | null
  raisedByAdminId: string
  raisedByAdminEmail: string | null
  note: string
  status: ModerationFlagStatus
  resolvedByAdminId: string | null
  resolvedByAdminEmail: string | null
  resolvedAt: string | null
  resolutionNote: string | null
  createdAt: string
  updatedAt: string
}

export function listModerationFlags(
  params: { status?: ModerationFlagStatus; page?: number; size?: number } = {},
): Promise<Page<ModerationFlag>> {
  return request<Page<ModerationFlag>>('GET', `/admin/moderation-flags${buildQuery(params)}`)
}

export function createModerationFlag(payload: {
  targetType: ModerationTargetType
  targetId: string
  note: string
}): Promise<ModerationFlag> {
  return request<ModerationFlag>('POST', '/admin/moderation-flags', payload)
}

export function resolveModerationFlag(flagId: string, resolutionNote: string): Promise<ModerationFlag> {
  return request<ModerationFlag>('PATCH', `/admin/moderation-flags/${flagId}/resolve`, { resolutionNote })
}

// ===== PATH Connect reports (real end-user reports — distinct from the admin-raised
// moderation flags above; see the backend's path_connect_reports migration comment) =====

export type PathConnectReportReason = 'INAPPROPRIATE_CONTENT' | 'HARASSMENT' | 'SPAM' | 'OTHER'
export type PathConnectReportStatus = 'OPEN' | 'REVIEWED' | 'DISMISSED'

export type PathConnectReport = {
  id: string
  reporterEmail: string | null
  representativeId: string
  representativeDisplayName: string | null
  companyName: string | null
  requestId: string | null
  reason: PathConnectReportReason
  details: string | null
  status: PathConnectReportStatus
  reviewedByAdminEmail: string | null
  reviewedAt: string | null
  resolutionNote: string | null
  createdAt: string
}

export function listPathConnectReports(
  params: { status?: PathConnectReportStatus; page?: number; size?: number } = {},
): Promise<Page<PathConnectReport>> {
  return request<Page<PathConnectReport>>('GET', `/admin/path-connect-reports${buildQuery(params)}`)
}

export function reviewPathConnectReport(
  reportId: string,
  payload: { status: 'REVIEWED' | 'DISMISSED'; resolutionNote?: string; revokeRepresentative: boolean },
): Promise<PathConnectReport> {
  return request<PathConnectReport>('PATCH', `/admin/path-connect-reports/${reportId}/review`, payload)
}

// ===== Settings (read-only, no secrets) =====

export type AdminSettings = {
  aiEvidenceAnalysisMode: string
  aiEvidenceAnalysisPrivacyReviewPassed: boolean
  aiRubricDraftMode: string
  supportNotificationEmail: string
}

export function getSettings(): Promise<AdminSettings> {
  return request<AdminSettings>('GET', '/admin/settings')
}

// ===== Content moderation (end-user reports — distinct from admin-raised ModerationFlag above) =====

export type ModerationStatus = 'PENDING' | 'DISMISSED' | 'ACTIONED'
export type ModerationDecision = 'DISMISS' | 'REMOVE_LISTING' | 'SUSPEND_TARGET'
export type ModerationReport = {
  id: string; targetType: 'INTERNSHIP' | 'COMPANY' | 'APPLICANT'; targetId: string;
  internshipId: string | null; targetName: string | null; listingDescription: string | null;
  reason: string; details: string; status: ModerationStatus; resolution: ModerationDecision | null;
  createdAt: string; reviewedAt: string | null;
}
export function getModerationReports(status: ModerationStatus, offset: number): Promise<ModerationReport[]> {
  return request('GET', `/admin/moderation/reports?status=${status}&offset=${offset}`)
}
export function decideModerationReport(id: string, decision: ModerationDecision): Promise<void> {
  return request('PATCH', `/admin/moderation/reports/${id}`, { decision })
}
