const technologies = [
  { name: 'React', icon: 'bi-filetype-tsx' },
  { name: 'Java', icon: 'bi-cup-hot' },
  { name: 'Spring Boot', icon: 'bi-gear-wide-connected' },
  { name: 'AWS S3', icon: 'bi-bucket' },
  { name: 'AWS Textract', icon: 'bi-file-text' },
  { name: 'PostgreSQL', icon: 'bi-database' },
]

export const TechnologyStrip = () => {
  return (
    <section className="border-y border-slate-200/80 bg-white py-6">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <div className="flex flex-col md:flex-row items-center justify-between gap-4">
          <p className="text-xs font-semibold uppercase tracking-wider text-slate-400">
            Built with proven technologies
          </p>
          <div className="flex flex-wrap items-center justify-center gap-x-8 gap-y-3">
            {technologies.map((tech) => (
              <div
                key={tech.name}
                className="inline-flex items-center gap-2 text-sm font-medium text-slate-600"
              >
                <i className={`bi ${tech.icon} text-blue-600`} />
                <span>{tech.name}</span>
              </div>
            ))}
          </div>
        </div>
      </div>
    </section>
  )
}
