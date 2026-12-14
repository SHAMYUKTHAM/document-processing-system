import { DocFlowLogo } from './DocFlowLogo'
import { Reveal } from './Reveal'

const previewStats = [
  { label: 'Total Documents', value: '128', icon: 'bi-collection', tone: 'text-blue-600 bg-blue-50' },
  { label: 'Pending', value: '6', icon: 'bi-clock', tone: 'text-amber-600 bg-amber-50' },
  { label: 'Processing', value: '4', icon: 'bi-arrow-repeat', tone: 'text-sky-600 bg-sky-50' },
  { label: 'Completed', value: '115', icon: 'bi-check-circle', tone: 'text-emerald-600 bg-emerald-50' },
  { label: 'Failed', value: '3', icon: 'bi-x-circle', tone: 'text-red-600 bg-red-50' },
]

const sampleDocuments = [
  {
    name: 'Invoice_2026.pdf',
    type: 'application/pdf',
    date: 'Dec 10, 2026',
    status: 'Completed',
    badgeClass: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  },
  {
    name: 'Report_December.pdf',
    type: 'application/pdf',
    date: 'Dec 09, 2026',
    status: 'Processing',
    badgeClass: 'bg-blue-50 text-blue-700 border-blue-200',
  },
  {
    name: 'Application_Form.png',
    type: 'image/png',
    date: 'Dec 08, 2026',
    status: 'Pending',
    badgeClass: 'bg-amber-50 text-amber-700 border-amber-200',
  },
  {
    name: 'Customer_Details.jpg',
    type: 'image/jpeg',
    date: 'Dec 07, 2026',
    status: 'Completed',
    badgeClass: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  },
]

const previewSidebar = [
  { label: 'Dashboard', icon: 'bi-grid-1x2', active: true },
  { label: 'Upload Documents', icon: 'bi-cloud-arrow-up', active: false },
  { label: 'Search Documents', icon: 'bi-search', active: false },
  { label: 'History', icon: 'bi-clock-history', active: false },
  { label: 'Settings', icon: 'bi-gear', active: false },
]

export const DashboardPreview = () => {
  return (
    <section className="py-20 lg:py-24 bg-[#f8fafc]">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <Reveal>
          <div className="text-center max-w-2xl mx-auto">
            <span className="text-xs font-semibold uppercase tracking-wider text-blue-600">
              Workspace Preview
            </span>
            <h2 className="mt-2 text-3xl sm:text-4xl font-bold tracking-tight text-[#0f172a]">
              A Clean Workspace Built for Visibility
            </h2>
            <p className="mt-3 text-base text-slate-600">
              Preview the DocFlow dashboard where you monitor document counts, search files, and
              review extracted content.
            </p>
          </div>
        </Reveal>

        <Reveal delayMs={100}>
          <div className="mt-12 rounded-2xl border border-slate-200/90 bg-white shadow-[0_16px_48px_rgba(15,23,42,0.08)] overflow-hidden">
            {/* Preview Top Navigation */}
            <div className="flex items-center justify-between gap-4 border-b border-slate-200 bg-white px-4 sm:px-6 py-3.5">
              <DocFlowLogo />

              <div className="hidden sm:flex items-center flex-1 max-w-sm mx-4">
                <div className="relative w-full">
                  <i className="bi bi-search absolute left-3 top-1/2 -translate-y-1/2 text-slate-400 text-xs" />
                  <input
                    type="text"
                    readOnly
                    value=""
                    placeholder="Search documents..."
                    aria-label="Preview search bar"
                    className="w-full pl-8 pr-3 py-1.5 text-xs rounded-lg border border-slate-200 bg-slate-50 text-slate-600 focus:outline-none cursor-default"
                  />
                </div>
              </div>

              <div className="flex items-center gap-2.5">
                <span className="inline-flex items-center justify-center w-8 h-8 rounded-full bg-blue-600 text-white text-xs font-semibold">
                  DF
                </span>
              </div>
            </div>

            {/* Preview Body */}
            <div className="grid grid-cols-1 lg:grid-cols-12">
              {/* Preview Sidebar */}
              <div className="hidden lg:block lg:col-span-3 border-r border-slate-200 bg-slate-50/70 p-4 space-y-1">
                {previewSidebar.map((item) => (
                  <div
                    key={item.label}
                    className={`flex items-center gap-2.5 px-3 py-2 rounded-lg text-xs font-medium ${
                      item.active
                        ? 'bg-blue-50 text-blue-600 border border-blue-100'
                        : 'text-slate-600'
                    }`}
                  >
                    <i className={`bi ${item.icon}`} />
                    <span>{item.label}</span>
                  </div>
                ))}
              </div>

              {/* Preview Main Content */}
              <div className="lg:col-span-9 p-4 sm:p-6 bg-white space-y-6">
                {/* Preview Stat Cards */}
                <div className="grid grid-cols-2 sm:grid-cols-3 xl:grid-cols-5 gap-3">
                  {previewStats.map((stat) => (
                    <div
                      key={stat.label}
                      className="rounded-xl border border-slate-200/80 bg-white p-3.5 shadow-xs"
                    >
                      <div className="flex items-center justify-between gap-2">
                        <div>
                          <p className="text-[11px] font-medium text-slate-500">{stat.label}</p>
                          <p className="text-lg font-bold text-[#0f172a] mt-0.5">{stat.value}</p>
                        </div>
                        <span
                          className={`w-8 h-8 rounded-lg inline-flex items-center justify-center text-sm ${stat.tone}`}
                        >
                          <i className={`bi ${stat.icon}`} />
                        </span>
                      </div>
                    </div>
                  ))}
                </div>

                {/* Preview Recent Documents Table */}
                <div className="rounded-xl border border-slate-200/80 overflow-hidden">
                  <div className="px-4 py-3 border-b border-slate-100 bg-slate-50/60 flex items-center justify-between">
                    <span className="text-xs font-semibold text-[#0f172a]">
                      Recent Documents
                    </span>
                    <span className="text-[11px] text-slate-400">Sample preview data</span>
                  </div>
                  <div className="overflow-x-auto">
                    <table className="w-full text-left border-collapse min-w-[540px]">
                      <thead>
                        <tr className="border-b border-slate-100 text-[11px] uppercase tracking-wider text-slate-500">
                          <th className="py-2.5 px-4 font-semibold">Document Name</th>
                          <th className="py-2.5 px-4 font-semibold">File Type</th>
                          <th className="py-2.5 px-4 font-semibold">Upload Date</th>
                          <th className="py-2.5 px-4 font-semibold">Processing Status</th>
                          <th className="py-2.5 px-4 font-semibold text-right">Action</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-slate-100 text-xs">
                        {sampleDocuments.map((doc) => (
                          <tr key={doc.name} className="hover:bg-slate-50/70 transition-colors">
                            <td className="py-2.5 px-4 font-medium text-[#0f172a] flex items-center gap-2">
                              <i className="bi bi-file-earmark-text text-blue-600" />
                              <span>{doc.name}</span>
                            </td>
                            <td className="py-2.5 px-4 text-slate-500">{doc.type}</td>
                            <td className="py-2.5 px-4 text-slate-500">{doc.date}</td>
                            <td className="py-2.5 px-4">
                              <span
                                className={`inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-medium border ${doc.badgeClass}`}
                              >
                                {doc.status}
                              </span>
                            </td>
                            <td className="py-2.5 px-4 text-right font-semibold text-blue-600">
                              View
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </Reveal>
      </div>
    </section>
  )
}
