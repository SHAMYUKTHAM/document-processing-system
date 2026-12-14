import { Reveal } from './Reveal'

const pillars = [
  {
    title: 'Cloud-Based Document Storage',
    description:
      'Uploaded files are stored under unique document keys using presigned upload and download URLs.',
    icon: 'bi-cloud',
  },
  {
    title: 'Controlled Application Access',
    description:
      'JWT-authenticated endpoints and role checks ensure users only access their own documents.',
    icon: 'bi-shield-lock',
  },
  {
    title: 'Organized Document Management',
    description:
      'Keep metadata, file types, sizes, and extracted text structured and searchable in one place.',
    icon: 'bi-folder-check',
  },
  {
    title: 'Processing Status Visibility',
    description:
      'Monitor every document as it moves through Pending, Processing, Completed, or Failed states.',
    icon: 'bi-eye',
  },
  {
    title: 'Reliable Processing Workflow',
    description:
      'Error messages and retry counts are recorded cleanly with support for retrying failed documents.',
    icon: 'bi-arrow-clockwise',
  },
]

export const SecuritySection = () => {
  return (
    <section id="about" className="py-20 lg:py-24 bg-white">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-12 items-center">
          <Reveal className="lg:col-span-5">
            <span className="text-xs font-semibold uppercase tracking-wider text-blue-600">
              Built for Reliability
            </span>
            <h2 className="mt-2 text-3xl sm:text-4xl font-bold tracking-tight text-[#0f172a]">
              Your Documents Deserve a Reliable Workflow
            </h2>
            <p className="mt-4 text-base text-slate-600 leading-relaxed">
              DocFlow brings structured upload handling, authenticated access, and clear status
              visibility together so nothing gets lost between upload and extraction.
            </p>
          </Reveal>

          <div className="lg:col-span-7 grid grid-cols-1 sm:grid-cols-2 gap-4">
            {pillars.map((item, index) => (
              <Reveal key={item.title} delayMs={index * 60}>
                <div className="h-full rounded-xl border border-slate-200/80 bg-[#f8fafc] p-5 hover:bg-white hover:border-blue-200 hover:shadow-sm transition-all duration-200">
                  <div className="w-9 h-9 rounded-lg bg-blue-50 text-blue-600 inline-flex items-center justify-center text-base">
                    <i className={`bi ${item.icon}`} />
                  </div>
                  <h3 className="mt-3 text-sm font-semibold text-[#0f172a]">
                    {item.title}
                  </h3>
                  <p className="mt-1.5 text-xs sm:text-sm text-slate-600 leading-relaxed">
                    {item.description}
                  </p>
                </div>
              </Reveal>
            ))}
          </div>
        </div>
      </div>
    </section>
  )
}
