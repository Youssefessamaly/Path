import type { ApprovalStatus } from '../lib/api'

const LABELS: Record<ApprovalStatus, string> = {
  PENDING: 'Pending',
  APPROVED: 'Approved',
  REJECTED: 'Rejected',
  SUSPENDED: 'Suspended',
}

const CLASS_NAMES: Record<ApprovalStatus, string> = {
  PENDING: 'badge badge-pending',
  APPROVED: 'badge badge-approved',
  REJECTED: 'badge badge-rejected',
  SUSPENDED: 'badge badge-suspended',
}

/** The only four approval states that exist — amber/green/red/slate, matching the Pathora
 *  palette. SUSPENDED is deliberately visually distinct from REJECTED (see ApprovalStatus on
 *  the backend): one never passed review, the other was approved and later revoked. */
export function StatusBadge({ status }: { status: ApprovalStatus }) {
  return <span className={CLASS_NAMES[status]}>{LABELS[status]}</span>
}
