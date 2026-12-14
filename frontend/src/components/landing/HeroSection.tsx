import { useNavigate } from 'react-router-dom'

export const HeroSection = () => {
  const navigate = useNavigate()

  const scrollToFeatures = () => {
    const el = document.getElementById('features')
    if (el) {
      el.scrollIntoView({ behavior: 'smooth', block: 'start' })
    }
  }

  const pipelineStages = [
    { label: 'Document Upload', status: 'done' },
    { label: 'Processing', status: 'done' },
    { label: 'Data Extraction', status: 'active' },
    { label: 'Completed', status: 'ready' },
  ]

  return (
    <section
      id="home"
      className="relative overflow-hidden bg-gradient-to-b from-white via-[#f8fafc] to-[#f1f5f9] pt-14 pb-20 lg:pt-20 lg:pb-24"
    >
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-12 lg:gap-10 items-center">
          {/* Left Column */}
          <div className="lg:col-span-6 animate-fade-up">
            <div className="inline-flex items-center gap-2 rounded-full border border-blue-200/80 bg-blue-50/80 px-3.5 py-1 text-xs font-semibold text-blue-700 mb-6">
              <span className="w-1.5 h-1.5 rounded-full bg-blue-600" />
              <span>Intelligent Document Processing Platform</span>
            </div>

            <h1 className="text-4xl sm:text-5xl lg:text-[3.25rem] font-bold tracking-tight text-[#0f172a] leading-[1.12]">
              Your Documents.{' '}
              <span className="text-blue-600">Processed Intelligently.</span>
            </h1>

            <p className="mt-5 text-base sm:text-lg text-slate-600 leading-relaxed max-w-xl">
              Upload, process, extract, and manage your documents effortlessly with DocFlow. A
              smarter way to turn documents into structured information.
            </p>

            <div className="mt-8 flex flex-col sm:flex-row items-stretch sm:items-center gap-3.5">
              <button
                type="button"
                onClick={() => navigate('/register')}
                className="inline-flex items-center justify-center gap-2 px-6 py-3 rounded-lg text-sm font-semibold text-white bg-blue-600 hover:bg-blue-700 shadow-sm hover:-translate-y-0.5 transition-all duration-200"
              >
                <span>Get Started</span>
                <i className="bi bi-arrow-right" />
              </button>
              <button
                type="button"
                onClick={scrollToFeatures}
                className="inline-flex items-center justify-center gap-2 px-6 py-3 rounded-lg text-sm font-semibold text-[#0f172a] bg-white border border-slate-200 hover:border-slate-300 hover:bg-slate-50 transition-all duration-200"
              >
                <span>Explore Features</span>
              </button>
            </div>

            <div className="mt-8 flex flex-wrap items-center gap-x-6 gap-y-2 text-xs text-slate-500">
              <span className="inline-flex items-center gap-1.5">
                <i className="bi bi-file-earmark-pdf text-blue-600" />
                PDF, PNG &amp; JPG support
              </span>
              <span className="inline-flex items-center gap-1.5">
                <i className="bi bi-cloud-check text-blue-600" />
                Cloud-backed storage flow
              </span>
              <span className="inline-flex items-center gap-1.5">
                <i className="bi bi-check2-circle text-blue-600" />
                Real-time status tracking
              </span>
            </div>
          </div>

          {/* Right Column: Clean SaaS Product Illustration */}
          <div className="lg:col-span-6 animate-fade-up">
            <div className="relative mx-auto max-w-lg lg:max-w-none">
              {/* Central Processing Panel */}
              <div className="relative rounded-2xl border border-slate-200/90 bg-white p-5 sm:p-6 shadow-[0_12px_36px_rgba(15,23,42,0.07)]">
                {/* Panel Header */}
                <div className="flex items-center justify-between pb-4 border-b border-slate-100">
                  <div className="flex items-center gap-2.5">
                    <span className="w-8 h-8 rounded-lg bg-blue-50 text-blue-600 inline-flex items-center justify-center">
                      <i className="bi bi-cpu" />
                    </span>
                    <div>
                      <p className="text-xs font-semibold text-[#0f172a]">
                        Processing Pipeline
                      </p>
                      <p className="text-[11px] text-slate-500">
                        Automated extraction workflow
                      </p>
                    </div>
                  </div>
                  <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 border border-emerald-200 px-2.5 py-1 text-[11px] font-medium text-emerald-700">
                    <span className="w-1.5 h-1.5 rounded-full bg-emerald-500" />
                    Active
                  </span>
                </div>

                {/* Workflow Indicator: Document Upload -> Processing -> Data Extraction -> Completed */}
                <div className="mt-5 grid grid-cols-2 sm:grid-cols-4 gap-2">
                  {pipelineStages.map((stage, index) => (
                    <div
                      key={stage.label}
                      className={`rounded-lg border p-2.5 text-center transition-colors ${
                        stage.status === 'active'
                          ? 'border-blue-300 bg-blue-50/70'
                          : 'border-slate-200/80 bg-slate-50/70'
                      }`}
                    >
                      <div className="flex items-center justify-center gap-1 text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                        <span>0{index + 1}</span>
                      </div>
                      <p className="mt-1 text-[11px] font-semibold text-[#0f172a] leading-tight">
                        {stage.label}
                      </p>
                    </div>
                  ))}
                </div>

                {/* Floating File Cards & Cloud Storage Row */}
                <div className="mt-5 grid grid-cols-1 sm:grid-cols-2 gap-3.5">
                  {/* Floating PDF Card */}
                  <div className="animate-float-slow rounded-xl border border-slate-200 bg-slate-50/70 p-3.5 hover:border-blue-300 transition-colors">
                    <div className="flex items-center justify-between">
                      <div className="flex items-center gap-2.5 min-w-0">
                        <span className="w-8 h-8 rounded-lg bg-red-50 text-red-600 inline-flex items-center justify-center flex-shrink-0">
                          <i className="bi bi-file-earmark-pdf-fill" />
                        </span>
                        <div className="min-w-0">
                          <p className="text-xs font-semibold text-[#0f172a] truncate">
                            Invoice_2026.pdf
                          </p>
                          <p className="text-[11px] text-slate-500">PDF · 1.4 MB</p>
                        </div>
                      </div>
                      <span className="rounded-full bg-emerald-50 px-2 py-0.5 text-[10px] font-semibold text-emerald-700 border border-emerald-200">
                        Completed
                      </span>
                    </div>

                    {/* PNG & JPG Indicators */}
                    <div className="mt-3 pt-2.5 border-t border-slate-200/70 flex items-center gap-2">
                      <span className="inline-flex items-center gap-1 rounded-md bg-white border border-slate-200 px-2 py-0.5 text-[10px] font-medium text-slate-600">
                        <i className="bi bi-file-earmark-image text-blue-600" />
                        PNG
                      </span>
                      <span className="inline-flex items-center gap-1 rounded-md bg-white border border-slate-200 px-2 py-0.5 text-[10px] font-medium text-slate-600">
                        <i className="bi bi-file-earmark-image text-sky-600" />
                        JPG
                      </span>
                      <span className="ml-auto inline-flex items-center gap-1 text-[10px] text-slate-500">
                        <i className="bi bi-cloud text-blue-600" />
                        S3 Storage
                      </span>
                    </div>
                  </div>

                  {/* Extracted Information Preview Card */}
                  <div className="animate-float-delayed rounded-xl border border-slate-200 bg-white p-3.5 shadow-xs hover:border-blue-300 transition-colors">
                    <div className="flex items-center justify-between mb-2">
                      <span className="text-[11px] font-semibold text-[#0f172a] flex items-center gap-1.5">
                        <i className="bi bi-braces text-blue-600" />
                        Extracted Text
                      </span>
                      <span className="text-[10px] font-medium text-blue-600 bg-blue-50 px-2 py-0.5 rounded-full">
                        Structured
                      </span>
                    </div>
                    <div className="space-y-1.5 rounded-lg bg-slate-50 border border-slate-100 p-2.5 font-mono text-[11px] text-slate-600">
                      <div className="flex justify-between">
                        <span className="text-slate-400">document:</span>
                        <span className="text-[#0f172a] font-medium">Invoice #2026</span>
                      </div>
                      <div className="flex justify-between">
                        <span className="text-slate-400">amount:</span>
                        <span className="text-[#0f172a] font-medium">$2,480.00</span>
                      </div>
                      <div className="flex justify-between">
                        <span className="text-slate-400">status:</span>
                        <span className="text-emerald-600 font-medium">COMPLETED</span>
                      </div>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>
  )
}
