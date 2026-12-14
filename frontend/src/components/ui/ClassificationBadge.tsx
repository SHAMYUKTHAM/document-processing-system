import type { DocumentType } from '../../types'

const TYPE_STYLES: Record<DocumentType, string> = {
  INVOICE:
    'bg-[#EFF6FF] text-[#1D4ED8] border-[#BFDBFE] dark:bg-blue-950/60 dark:text-blue-300 dark:border-blue-900',
  RESUME:
    'bg-[#F0FDF4] text-[#15803D] border-[#BBF7D0] dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-900',
  MARKSHEET:
    'bg-[#EEF2FF] text-[#4338CA] border-[#C7D2FE] dark:bg-indigo-950/60 dark:text-indigo-300 dark:border-indigo-900',
  AUTO: 'bg-[#F1F5F9] text-[#475569] border-[#E2E8F0] dark:bg-slate-800 dark:text-slate-300 dark:border-slate-700',
  OTHER:
    'bg-[#F1F5F9] text-[#475569] border-[#E2E8F0] dark:bg-slate-800 dark:text-slate-300 dark:border-slate-700',
}

interface ClassificationBadgeProps {
  requestedType?: DocumentType | string | null
  detectedType?: DocumentType | string | null
  confidence?: number | null
  requiresManualReview?: boolean
  reason?: string | null
  status?: string | null
  compact?: boolean
}

export const formatDocumentTypeLabel = (type?: DocumentType | string | null): string => {
  if (!type) return 'Pending'
  switch (type) {
    case 'INVOICE':
      return 'Invoice'
    case 'RESUME':
      return 'Resume'
    case 'MARKSHEET':
      return 'Marksheet'
    case 'AUTO':
      return 'Auto'
    case 'OTHER':
      return 'Other'
    default:
      return 'Other'
  }
}

export const formatConfidencePercent = (confidence?: number | null): string | null => {
  if (confidence === null || confidence === undefined || typeof confidence !== 'number' || Number.isNaN(confidence)) {
    return null
  }
  const clamped = Math.max(0, Math.min(1, confidence))
  return `${Math.round(clamped * 100)}%`
}

const resolveBadgeStyle = (type?: DocumentType | string | null): string => {
  if (type && type in TYPE_STYLES) {
    return TYPE_STYLES[type as DocumentType]
  }
  return TYPE_STYLES.OTHER
}

export const ClassificationBadge = ({
  requestedType,
  detectedType,
  confidence,
  requiresManualReview,
  reason,
  status,
  compact = false,
}: ClassificationBadgeProps) => {
  const effectiveRequested = requestedType || 'AUTO'
  const isInFlight = !detectedType && (status === 'PENDING' || status === 'PROCESSING')
  const badgeTypeKey = detectedType || (isInFlight ? 'AUTO' : effectiveRequested)
  const badgeStyle = resolveBadgeStyle(badgeTypeKey)
  const confidenceText = detectedType ? formatConfidencePercent(confidence) : null
  const safeReason = reason || undefined

  let primaryLabel: string
  if (detectedType) {
    primaryLabel = formatDocumentTypeLabel(detectedType)
  } else if (isInFlight) {
    primaryLabel =
      effectiveRequested === 'AUTO'
        ? 'Pending'
        : `${formatDocumentTypeLabel(effectiveRequested)} · Pending`
  } else if (status === 'COMPLETED') {
    primaryLabel = 'Other'
  } else {
    primaryLabel = formatDocumentTypeLabel(effectiveRequested)
  }

  return (
    <div
      className="flex flex-wrap items-center gap-1.5 min-w-0 max-w-full"
      title={safeReason}
    >
      <span
        className={`inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-xs font-medium border max-w-full truncate ${badgeStyle}`}
      >
        {isInFlight && <i className="bi bi-clock text-[10px] flex-shrink-0" />}
        <span className="truncate">{primaryLabel}</span>
        {confidenceText && (
          <span className="opacity-80 font-semibold flex-shrink-0">· {confidenceText}</span>
        )}
      </span>

      {!compact && detectedType && effectiveRequested !== detectedType && (
        <span className="text-[11px] text-[#64748B] dark:text-slate-400 break-words">
          Req: {formatDocumentTypeLabel(effectiveRequested)}
        </span>
      )}

      {requiresManualReview && (
        <span
          title={safeReason || 'Manual review required'}
          className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-medium bg-[#FEF3C7] text-[#B45309] border border-[#FDE68A] dark:bg-amber-950/60 dark:text-amber-300 dark:border-amber-900 flex-shrink-0"
        >
          <i className="bi bi-exclamation-triangle-fill text-[10px]" />
          <span>Review</span>
        </span>
      )}
    </div>
  )
}
