import { Reveal } from './Reveal'

const features = [
  {
    title: 'Secure Document Storage',
    description:
      'Store uploaded documents using cloud-based storage with private bucket access and presigned upload URLs.',
    icon: 'bi-cloud-check',
  },
  {
    title: 'Automated Text Extraction',
    description:
      'Extract useful information from supported PDF, PNG, and JPG documents using AWS Textract when configured.',
    icon: 'bi-file-earmark-text',
  },
  {
    title: 'Processing Status Tracking',
    description:
      'Track every document lifecycle stage clearly across Pending, Processing, Completed, and Failed states.',
    icon: 'bi-activity',
    badges: ['Pending', 'Processing', 'Completed', 'Failed'],
  },
  {
    title: 'Document Search',
    description:
      'Find previously uploaded documents quickly by file name right inside your workspace.',
    icon: 'bi-search',
  },
  {
    title: 'Processing History',
    description:
      'Access previously uploaded documents, upload timestamps, processing times, and extraction details.',
    icon: 'bi-clock-history',
  },
  {
    title: 'Reliable Processing',
    description:
      'Support manual retry handling and retry count tracking for failed document processing workflows.',
    icon: 'bi-arrow-repeat',
  },
]

export const FeaturesSection = () => {
  return (
    <section id="features" className="py-20 lg:py-24 bg-[#f8fafc]">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <Reveal>
          <div className="text-center max-w-2xl mx-auto">
            <span className="text-xs font-semibold uppercase tracking-wider text-blue-600">
              Platform Capabilities
            </span>
            <h2 className="mt-2 text-3xl sm:text-4xl font-bold tracking-tight text-[#0f172a]">
              Everything You Need to Process Documents
            </h2>
            <p className="mt-3 text-base text-slate-600">
              Manage your document workflow from upload to extraction in one centralized workspace.
            </p>
          </div>
        </Reveal>

        <div className="mt-14 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-6">
          {features.map((feature, index) => (
            <Reveal key={feature.title} delayMs={index * 60}>
              <div className="h-full rounded-xl border border-slate-200/90 bg-white p-6 shadow-[0_2px_10px_rgba(15,23,42,0.03)] hover:-translate-y-1 hover:shadow-[0_10px_28px_rgba(15,23,42,0.08)] hover:border-blue-200 transition-all duration-200">
                <div className="w-11 h-11 rounded-lg bg-blue-50 border border-blue-100 text-blue-600 inline-flex items-center justify-center text-lg">
                  <i className={`bi ${feature.icon}`} />
                </div>
                <h3 className="mt-4 text-lg font-semibold text-[#0f172a]">
                  {feature.title}
                </h3>
                <p className="mt-2 text-sm text-slate-600 leading-relaxed">
                  {feature.description}
                </p>
                {feature.badges && (
                  <div className="mt-4 flex flex-wrap gap-1.5">
                    {feature.badges.map((status) => (
                      <span
                        key={status}
                        className="rounded-full bg-slate-100 border border-slate-200 px-2.5 py-0.5 text-[11px] font-medium text-slate-700"
                      >
                        {status}
                      </span>
                    ))}
                  </div>
                )}
              </div>
            </Reveal>
          ))}
        </div>
      </div>
    </section>
  )
}
