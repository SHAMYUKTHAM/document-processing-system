export const DocFlowLogo = ({ light = false }: { light?: boolean }) => {
  return (
    <span className="inline-flex items-center gap-2.5 select-none">
      <span className="relative inline-flex items-center justify-center w-9 h-9 rounded-lg bg-[#0f172a] text-white shadow-xs border border-slate-800/20">
        <i className="bi bi-file-earmark-text text-lg" />
        <span className="absolute -bottom-1 -right-1 inline-flex items-center justify-center w-4 h-4 rounded-full bg-blue-600 text-white ring-2 ring-white">
          <i className="bi bi-arrow-repeat text-[9px]" />
        </span>
      </span>
      <span
        className={`text-lg font-bold tracking-tight ${
          light ? 'text-white' : 'text-[#0f172a]'
        }`}
      >
        DocFlow
      </span>
    </span>
  )
}
