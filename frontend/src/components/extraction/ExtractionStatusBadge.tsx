import type { ExtractionStatus } from '../../types'

const STYLES: Record<ExtractionStatus, string> = {
  COMPLETED:
    'bg-[#DCFCE7] text-[#15803D] border-[#BBF7D0] dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-900',
  PARTIAL:
    'bg-[#DBEAFE] text-[#1D4ED8] border-[#BFDBFE] dark:bg-blue-950/60 dark:text-blue-300 dark:border-blue-900',
  NEEDS_REVIEW:
    'bg-[#FEF3C7] text-[#B45309] border-[#FDE68A] dark:bg-amber-950/60 dark:text-amber-300 dark:border-amber-900',
  FAILED:
    'bg-[#FEE2E2] text-[#B91C1C] border-[#FECACA] dark:bg-red-950/60 dark:text-red-300 dark:border-red-900',
}

const LABELS: Record<ExtractionStatus, string> = {
  COMPLETED: 'Extraction Completed',
  PARTIAL: 'Partial Extraction',
  NEEDS_REVIEW: 'Needs Review',
  FAILED: 'Extraction Failed',
}

export const ExtractionStatusBadge = ({ status }: { status?: ExtractionStatus | string | null }) => {
  if (!status) {
    return (
      <span className="inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium border bg-[#F1F5F9] text-[#475569] border-[#E2E8F0] dark:bg-slate-800 dark:text-slate-300 dark:border-slate-700">
        Not Extracted
      </span>
    )
  }

  const key = status in STYLES ? (status as ExtractionStatus) : 'NEEDS_REVIEW'
  return (
    <span className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium border ${STYLES[key]}`}>
      {LABELS[key] || status}
    </span>
  )
}
