import type { MarksheetExtractedData, MarksheetSubject } from '../../types'

const displayValue = (val?: string | number | null): string => {
  if (val === null || val === undefined || String(val).trim() === '') {
    return 'Not available'
  }
  return String(val)
}

export const MarksheetExtractionView = ({ data }: { data: MarksheetExtractedData }) => {
  const subjects: MarksheetSubject[] = Array.isArray(data.subjects) ? data.subjects : []

  return (
    <div className="space-y-5">
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4 p-4 rounded-xl bg-white dark:bg-slate-900 border border-[#E2E8F0] dark:border-slate-800">
        <div>
          <span className="text-xs text-[#64748B] dark:text-slate-400 block">Student Name</span>
          <span className="text-sm font-semibold text-[#0F172A] dark:text-white break-words">
            {displayValue(data.studentName)}
          </span>
        </div>
        <div>
          <span className="text-xs text-[#64748B] dark:text-slate-400 block">Register Number</span>
          <span className="text-sm font-mono font-semibold text-[#0F172A] dark:text-white">
            {displayValue(data.registerNumber)}
          </span>
        </div>
        <div>
          <span className="text-xs text-[#64748B] dark:text-slate-400 block">Institution</span>
          <span className="text-sm font-medium text-[#0F172A] dark:text-white break-words">
            {displayValue(data.institutionName)}
          </span>
        </div>
        <div>
          <span className="text-xs text-[#64748B] dark:text-slate-400 block">Examination</span>
          <span className="text-sm font-medium text-[#0F172A] dark:text-white break-words">
            {displayValue(data.examinationName)}
          </span>
        </div>
        <div>
          <span className="text-xs text-[#64748B] dark:text-slate-400 block">Semester</span>
          <span className="text-sm font-medium text-[#0F172A] dark:text-white">
            {displayValue(data.semester)}
          </span>
        </div>
        <div>
          <span className="text-xs text-[#64748B] dark:text-slate-400 block">Academic Year</span>
          <span className="text-sm font-medium text-[#0F172A] dark:text-white">
            {displayValue(data.academicYear)}
          </span>
        </div>
      </div>

      <div className="grid grid-cols-2 sm:grid-cols-5 gap-3">
        <div className="p-3.5 rounded-xl bg-white dark:bg-slate-900 border border-[#E2E8F0] dark:border-slate-800">
          <span className="text-xs text-[#64748B] dark:text-slate-400 block">Total Marks</span>
          <span className="text-base font-bold text-[#0F172A] dark:text-white">
            {displayValue(data.totalMarks)}
          </span>
        </div>
        <div className="p-3.5 rounded-xl bg-white dark:bg-slate-900 border border-[#E2E8F0] dark:border-slate-800">
          <span className="text-xs text-[#64748B] dark:text-slate-400 block">Max Marks</span>
          <span className="text-base font-semibold text-[#0F172A] dark:text-white">
            {displayValue(data.maximumMarks)}
          </span>
        </div>
        <div className="p-3.5 rounded-xl bg-white dark:bg-slate-900 border border-[#E2E8F0] dark:border-slate-800">
          <span className="text-xs text-[#64748B] dark:text-slate-400 block">Percentage</span>
          <span className="text-base font-semibold text-[#0F172A] dark:text-white">
            {data.percentage !== null && data.percentage !== undefined ? `${data.percentage}%` : 'Not available'}
          </span>
        </div>
        <div className="p-3.5 rounded-xl bg-white dark:bg-slate-900 border border-[#E2E8F0] dark:border-slate-800">
          <span className="text-xs text-[#64748B] dark:text-slate-400 block">Grade / GPA</span>
          <span className="text-base font-semibold text-[#0F172A] dark:text-white">
            {displayValue(data.grade)}
          </span>
        </div>
        <div className="p-3.5 rounded-xl bg-[#EFF6FF] dark:bg-blue-950/40 border border-[#BFDBFE] dark:border-blue-900">
          <span className="text-xs text-[#1D4ED8] dark:text-blue-300 block font-medium">Result</span>
          <span className="text-base font-bold text-[#0F172A] dark:text-white">
            {displayValue(data.result)}
          </span>
        </div>
      </div>

      {subjects.length > 0 && (
        <div className="overflow-x-auto rounded-xl border border-[#E2E8F0] dark:border-slate-800 bg-white dark:bg-slate-900">
          <table className="w-full text-left border-collapse min-w-[640px]">
            <thead>
              <tr className="border-b border-[#E2E8F0] dark:border-slate-800 bg-[#F8FAFC] dark:bg-slate-800/50">
                <th className="py-2.5 px-3 text-xs font-semibold uppercase text-[#64748B] dark:text-slate-400">
                  Code
                </th>
                <th className="py-2.5 px-3 text-xs font-semibold uppercase text-[#64748B] dark:text-slate-400">
                  Subject
                </th>
                <th className="py-2.5 px-3 text-xs font-semibold uppercase text-[#64748B] dark:text-slate-400 text-right">
                  Internal
                </th>
                <th className="py-2.5 px-3 text-xs font-semibold uppercase text-[#64748B] dark:text-slate-400 text-right">
                  External
                </th>
                <th className="py-2.5 px-3 text-xs font-semibold uppercase text-[#64748B] dark:text-slate-400 text-right">
                  Marks
                </th>
                <th className="py-2.5 px-3 text-xs font-semibold uppercase text-[#64748B] dark:text-slate-400 text-right">
                  Max
                </th>
                <th className="py-2.5 px-3 text-xs font-semibold uppercase text-[#64748B] dark:text-slate-400 text-center">
                  Grade
                </th>
                <th className="py-2.5 px-3 text-xs font-semibold uppercase text-[#64748B] dark:text-slate-400 text-center">
                  Result
                </th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800 text-sm">
              {subjects.map((sub, idx) => (
                <tr key={idx}>
                  <td className="py-2.5 px-3 font-mono text-xs text-[#64748B] dark:text-slate-400">
                    {displayValue(sub.subjectCode)}
                  </td>
                  <td className="py-2.5 px-3 font-medium text-[#0F172A] dark:text-slate-200">
                    {displayValue(sub.subjectName)}
                  </td>
                  <td className="py-2.5 px-3 text-right text-[#64748B] dark:text-slate-400">
                    {displayValue(sub.internalMarks)}
                  </td>
                  <td className="py-2.5 px-3 text-right text-[#64748B] dark:text-slate-400">
                    {displayValue(sub.externalMarks)}
                  </td>
                  <td className="py-2.5 px-3 text-right font-semibold text-[#0F172A] dark:text-white">
                    {displayValue(sub.totalMarks)}
                  </td>
                  <td className="py-2.5 px-3 text-right text-[#64748B] dark:text-slate-400">
                    {displayValue(sub.maximumMarks)}
                  </td>
                  <td className="py-2.5 px-3 text-center text-[#0F172A] dark:text-slate-200">
                    {displayValue(sub.grade)}
                  </td>
                  <td className="py-2.5 px-3 text-center text-xs font-medium text-[#0F172A] dark:text-slate-200">
                    {displayValue(sub.result)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
