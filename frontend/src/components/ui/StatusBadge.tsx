const statusConfig: Record<
  string,
  { label: string; classes: string; dot: string }
> = {
  COMPLETED: {
    label: 'Completed',
    classes:
      'bg-[#DCFCE7] text-[#15803D] border-[#BBF7D0] dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-900',
    dot: 'bg-[#15803D] dark:bg-emerald-400',
  },
  FAILED: {
    label: 'Failed',
    classes:
      'bg-[#FEE2E2] text-[#B91C1C] border-[#FECACA] dark:bg-red-950/60 dark:text-red-300 dark:border-red-900',
    dot: 'bg-[#B91C1C] dark:bg-red-400',
  },
  PROCESSING: {
    label: 'Processing',
    classes:
      'bg-[#DBEAFE] text-[#1D4ED8] border-[#BFDBFE] dark:bg-blue-950/60 dark:text-blue-300 dark:border-blue-900',
    dot: 'bg-[#1D4ED8] dark:bg-blue-400',
  },
  PENDING: {
    label: 'Pending',
    classes:
      'bg-[#F1F5F9] text-[#475569] border-[#E2E8F0] dark:bg-slate-800 dark:text-slate-300 dark:border-slate-700',
    dot: 'bg-[#64748B] dark:bg-slate-400',
  },
}

export const StatusBadge = ({ status }: { status?: string | null }) => {
  const key = (status || 'PENDING').toUpperCase()
  const config = statusConfig[key] || statusConfig.PENDING

  return (
    <span
      className={`inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-xs font-medium border ${config.classes}`}
    >
      <span className={`w-1.5 h-1.5 rounded-full ${config.dot}`} />
      <span>{config.label}</span>
    </span>
  )
}
