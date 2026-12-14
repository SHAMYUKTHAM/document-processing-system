import type { EducationEntry, ResumeExtractedData, WorkExperienceEntry } from '../../types'

const displayValue = (val?: string | null): string => {
  if (!val || val.trim() === '') return 'Not available'
  return val
}

const SkillPillList = ({ title, items }: { title: string; items: string[] }) => {
  if (items.length === 0) return null
  return (
    <div>
      <span className="text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400 block mb-1.5">
        {title}
      </span>
      <div className="flex flex-wrap gap-1.5">
        {items.map((item) => (
          <span
            key={`${title}-${item}`}
            className="px-2.5 py-0.5 rounded-full text-xs font-medium bg-[#EFF6FF] text-[#1D4ED8] border border-[#BFDBFE] dark:bg-blue-950/60 dark:text-blue-300 dark:border-blue-900"
          >
            {item}
          </span>
        ))}
      </div>
    </div>
  )
}

export const ResumeExtractionView = ({ data }: { data: ResumeExtractedData }) => {
  const technicalSkills = Array.isArray(data.technicalSkills) ? data.technicalSkills : []
  const languages = Array.isArray(data.programmingLanguages) ? data.programmingLanguages : []
  const frameworks = Array.isArray(data.frameworks) ? data.frameworks : []
  const databases = Array.isArray(data.databases) ? data.databases : []
  const education: EducationEntry[] = Array.isArray(data.education) ? data.education : []
  const experience: WorkExperienceEntry[] = Array.isArray(data.workExperience) ? data.workExperience : []
  const certifications = Array.isArray(data.certifications) ? data.certifications : []
  const projects = Array.isArray(data.projects) ? data.projects : []

  return (
    <div className="space-y-5">
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 p-4 rounded-xl bg-white dark:bg-slate-900 border border-[#E2E8F0] dark:border-slate-800">
        <div>
          <span className="text-xs text-[#64748B] dark:text-slate-400 block">Candidate Name</span>
          <span className="text-sm font-semibold text-[#0F172A] dark:text-white break-words">
            {displayValue(data.candidateName)}
          </span>
        </div>
        <div>
          <span className="text-xs text-[#64748B] dark:text-slate-400 block">Email</span>
          <span className="text-sm font-medium text-[#0F172A] dark:text-white break-all">
            {displayValue(data.email)}
          </span>
        </div>
        <div>
          <span className="text-xs text-[#64748B] dark:text-slate-400 block">Phone</span>
          <span className="text-sm font-medium text-[#0F172A] dark:text-white">
            {displayValue(data.phone)}
          </span>
        </div>
        <div>
          <span className="text-xs text-[#64748B] dark:text-slate-400 block">Location</span>
          <span className="text-sm font-medium text-[#0F172A] dark:text-white">
            {displayValue(data.location)}
          </span>
        </div>
      </div>

      {data.professionalSummary && (
        <div className="p-4 rounded-xl bg-white dark:bg-slate-900 border border-[#E2E8F0] dark:border-slate-800">
          <h3 className="text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400 mb-1.5">
            Professional Summary
          </h3>
          <p className="text-sm text-[#0F172A] dark:text-slate-200 leading-relaxed">
            {data.professionalSummary}
          </p>
        </div>
      )}

      {(technicalSkills.length > 0 || languages.length > 0 || frameworks.length > 0 || databases.length > 0) && (
        <div className="p-4 rounded-xl bg-white dark:bg-slate-900 border border-[#E2E8F0] dark:border-slate-800 space-y-3">
          <SkillPillList title="Technical Skills" items={technicalSkills} />
          <SkillPillList title="Programming Languages" items={languages} />
          <SkillPillList title="Frameworks" items={frameworks} />
          <SkillPillList title="Databases" items={databases} />
        </div>
      )}

      {experience.length > 0 && (
        <div className="p-4 rounded-xl bg-white dark:bg-slate-900 border border-[#E2E8F0] dark:border-slate-800 space-y-3">
          <h3 className="text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
            Work Experience ({experience.length})
          </h3>
          <div className="divide-y divide-slate-100 dark:divide-slate-800">
            {experience.map((exp, idx) => (
              <div key={idx} className="py-2.5 first:pt-0 last:pb-0">
                <div className="flex flex-wrap items-baseline justify-between gap-2">
                  <p className="text-sm font-semibold text-[#0F172A] dark:text-white">
                    {displayValue(exp.designation)} · {displayValue(exp.company)}
                  </p>
                  <span className="text-xs text-[#64748B] dark:text-slate-400">
                    {exp.startDate || '?'} – {exp.endDate || '?'}
                  </span>
                </div>
                {exp.description && (
                  <p className="text-xs text-[#64748B] dark:text-slate-300 mt-1">{exp.description}</p>
                )}
              </div>
            ))}
          </div>
        </div>
      )}

      {education.length > 0 && (
        <div className="p-4 rounded-xl bg-white dark:bg-slate-900 border border-[#E2E8F0] dark:border-slate-800 space-y-3">
          <h3 className="text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
            Education ({education.length})
          </h3>
          <div className="divide-y divide-slate-100 dark:divide-slate-800">
            {education.map((edu, idx) => (
              <div key={idx} className="py-2.5 first:pt-0 last:pb-0 flex flex-wrap justify-between gap-2">
                <div>
                  <p className="text-sm font-semibold text-[#0F172A] dark:text-white">
                    {displayValue(edu.degree)}
                    {edu.fieldOfStudy ? ` in ${edu.fieldOfStudy}` : ''}
                  </p>
                  <p className="text-xs text-[#64748B] dark:text-slate-400">
                    {displayValue(edu.institution)}
                  </p>
                </div>
                <div className="text-right text-xs text-[#64748B] dark:text-slate-400">
                  <span>{edu.startYear ? `${edu.startYear}–${edu.endYear || ''}` : edu.endYear || 'Not available'}</span>
                  {edu.gradeOrPercentage && <p className="font-medium text-[#0F172A] dark:text-slate-200">{edu.gradeOrPercentage}</p>}
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {(certifications.length > 0 || projects.length > 0) && (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {certifications.length > 0 && (
            <div className="p-4 rounded-xl bg-white dark:bg-slate-900 border border-[#E2E8F0] dark:border-slate-800">
              <h3 className="text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400 mb-2">
                Certifications
              </h3>
              <ul className="list-disc list-inside space-y-1 text-sm text-[#0F172A] dark:text-slate-200">
                {certifications.map((cert, idx) => (
                  <li key={idx}>{cert}</li>
                ))}
              </ul>
            </div>
          )}
          {projects.length > 0 && (
            <div className="p-4 rounded-xl bg-white dark:bg-slate-900 border border-[#E2E8F0] dark:border-slate-800">
              <h3 className="text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400 mb-2">
                Projects
              </h3>
              <ul className="list-disc list-inside space-y-1 text-sm text-[#0F172A] dark:text-slate-200">
                {projects.map((proj, idx) => (
                  <li key={idx}>{proj}</li>
                ))}
              </ul>
            </div>
          )}
        </div>
      )}
    </div>
  )
}
