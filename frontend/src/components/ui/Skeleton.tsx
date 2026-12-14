export const SkeletonBlock = ({ className = '' }: { className?: string }) => (
  <div
    className={`animate-pulse rounded-lg bg-slate-200/80 dark:bg-slate-800 ${className}`}
    aria-hidden="true"
  />
)

export const DashboardSkeleton = () => (
  <div className="space-y-6">
    <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-4">
      {Array.from({ length: 5 }).map((_, i) => (
        <div
          key={i}
          className="rounded-xl border border-[#E2E8F0] dark:border-slate-800 bg-white dark:bg-slate-900 p-5 space-y-3"
        >
          <SkeletonBlock className="h-3.5 w-24" />
          <SkeletonBlock className="h-7 w-14" />
        </div>
      ))}
    </div>
    <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
      <SkeletonBlock className="h-72 lg:col-span-2 rounded-xl" />
      <SkeletonBlock className="h-72 rounded-xl" />
    </div>
    <SkeletonBlock className="h-64 rounded-xl" />
  </div>
)

export const TableSkeleton = ({ rows = 5 }: { rows?: number }) => (
  <div className="space-y-3 py-2">
    {Array.from({ length: rows }).map((_, i) => (
      <SkeletonBlock key={i} className="h-11 w-full" />
    ))}
  </div>
)
