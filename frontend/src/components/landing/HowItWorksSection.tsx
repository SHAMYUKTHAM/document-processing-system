import { Reveal } from './Reveal'

const steps = [
  {
    number: '01',
    title: 'Upload',
    description: 'Upload your PDF, PNG, or JPG documents through a simple interface.',
    icon: 'bi-cloud-arrow-up',
  },
  {
    number: '02',
    title: 'Process',
    description: 'Let the document processing workflow extract information automatically.',
    icon: 'bi-file-earmark-check',
  },
  {
    number: '03',
    title: 'Manage',
    description: 'Track processing status and access extracted information from your workspace.',
    icon: 'bi-grid-1x2',
  },
]

export const HowItWorksSection = () => {
  return (
    <section id="how-it-works" className="py-20 lg:py-24 bg-white">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <Reveal>
          <div className="text-center max-w-2xl mx-auto">
            <span className="text-xs font-semibold uppercase tracking-wider text-blue-600">
              How It Works
            </span>
            <h2 className="mt-2 text-3xl sm:text-4xl font-bold tracking-tight text-[#0f172a]">
              From Upload to Insights in Three Simple Steps
            </h2>
          </div>
        </Reveal>

        <div className="mt-14 relative">
          {/* Desktop Connecting Line */}
          <div
            aria-hidden="true"
            className="hidden md:block absolute top-11 left-[16%] right-[16%] h-px bg-gradient-to-r from-blue-200 via-blue-400 to-blue-200"
          />

          <div className="grid grid-cols-1 md:grid-cols-3 gap-8 relative">
            {steps.map((step, index) => (
              <Reveal key={step.number} delayMs={index * 90}>
                <div className="relative flex flex-col items-center text-center rounded-xl border border-slate-200/80 bg-[#f8fafc] p-7 hover:bg-white hover:shadow-md hover:border-blue-200 transition-all duration-200">
                  <div className="relative z-10 w-14 h-14 rounded-2xl bg-white border border-blue-200 text-blue-600 shadow-xs flex items-center justify-center text-2xl">
                    <i className={`bi ${step.icon}`} />
                  </div>
                  <span className="mt-4 inline-flex items-center rounded-full bg-blue-50 px-2.5 py-0.5 text-[11px] font-semibold text-blue-700 border border-blue-100">
                    Step {step.number}
                  </span>
                  <h3 className="mt-3 text-lg font-semibold text-[#0f172a]">
                    {step.title}
                  </h3>
                  <p className="mt-2 text-sm text-slate-600 leading-relaxed">
                    {step.description}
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
