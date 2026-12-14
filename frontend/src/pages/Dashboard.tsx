import { useState, useEffect, useCallback } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  BarChart,
  Bar,
  XAxis,
  YAxis,
  CartesianGrid,
  ResponsiveContainer,
  PieChart,
  Pie,
  Cell,
  Tooltip,
} from 'recharts'
import { dashboardApi, documentApi } from '../api'
import type { DocumentResponse } from '../api'
import type { DashboardStats } from '../types'
import { useAuth } from '../hooks/useAuth'
import { useTheme } from '../hooks/useTheme'
import { useToast } from '../hooks/useToast'
import { StatusBadge } from '../components/ui/StatusBadge'
import { ClassificationBadge } from '../components/ui/ClassificationBadge'
import { DashboardSkeleton } from '../components/ui/Skeleton'
import { extractApiErrorMessage, formatFileSize, formatTimestamp } from '../utils/format'

const statusDotColors: Record<string, string> = {
  COMPLETED: 'bg-[#15803D] dark:bg-emerald-400',
  PROCESSING: 'bg-[#1D4ED8] dark:bg-blue-400',
  PENDING: 'bg-[#64748B] dark:bg-slate-400',
  FAILED: 'bg-[#B91C1C] dark:bg-red-400',
}

export const Dashboard = () => {
  const { user } = useAuth()
  const { isDark } = useTheme()
  const toast = useToast()
  const navigate = useNavigate()
  const [stats, setStats] = useState<DashboardStats>({
    totalDocuments: 0,
    pendingDocuments: 0,
    processingDocuments: 0,
    completedDocuments: 0,
    failedDocuments: 0,
  })
  const [recentDocuments, setRecentDocuments] = useState<DocumentResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const loadData = useCallback(async () => {
    try {
      const [statsData, recentData] = await Promise.all([
        dashboardApi.getStatistics(),
        dashboardApi.getRecentDocuments(),
      ])
      setStats(statsData)
      setRecentDocuments(recentData || [])
      setError('')
    } catch (err) {
      setError(
        extractApiErrorMessage(
          err,
          'Failed to load dashboard data. Ensure the backend server is running.'
        )
      )
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    loadData()
  }, [loadData])

  const handleRetryFailed = async (documentId: string) => {
    try {
      await documentApi.retryDocument(documentId)
      toast.success('Retry queued', 'Document status reset to Pending.')
      await loadData()
    } catch (err) {
      toast.error('Retry failed', extractApiErrorMessage(err, 'Could not retry document'))
    }
  }

  const statusDistribution = [
    { name: 'Completed', value: stats.completedDocuments, fill: '#15803D' },
    { name: 'Pending', value: stats.pendingDocuments, fill: '#64748B' },
    { name: 'Processing', value: stats.processingDocuments, fill: '#2563EB' },
    { name: 'Failed', value: stats.failedDocuments, fill: '#B91C1C' },
  ]

  const summaryBars = [
    { name: 'Total', value: stats.totalDocuments },
    { name: 'Pending', value: stats.pendingDocuments },
    { name: 'Processing', value: stats.processingDocuments },
    { name: 'Completed', value: stats.completedDocuments },
    { name: 'Failed', value: stats.failedDocuments },
  ]

  const failedDocuments = recentDocuments.filter((d) => d.status === 'FAILED')
  const axisColor = isDark ? '#94a3b8' : '#64748B'
  const gridColor = isDark ? '#1e293b' : '#E2E8F0'

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl sm:text-3xl font-bold tracking-tight text-[#0F172A] dark:text-white">
            Overview
          </h1>
          <p className="text-sm text-[#64748B] dark:text-slate-400 mt-1">
            Welcome back, {user?.name || 'User'}. Real-time status of your document pipeline.
          </p>
        </div>
        <div className="flex items-center gap-2.5">
          <button
            type="button"
            onClick={loadData}
            className="inline-flex items-center justify-center gap-2 px-3.5 py-2.5 rounded-lg text-sm font-medium border border-[#E2E8F0] dark:border-slate-700 bg-white dark:bg-slate-900 text-[#0F172A] dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors"
          >
            <i className="bi bi-arrow-clockwise" />
            <span className="hidden sm:inline">Refresh</span>
          </button>
          <button
            type="button"
            onClick={() => navigate('/upload')}
            className="inline-flex items-center justify-center gap-2 px-4 py-2.5 rounded-lg text-sm font-semibold text-white bg-[#2563EB] hover:bg-[#1D4ED8] shadow-xs transition-colors"
          >
            <i className="bi bi-cloud-arrow-up" />
            <span>Upload Document</span>
          </button>
        </div>
      </div>

      {error && (
        <div
          role="alert"
          className="p-4 bg-[#FEE2E2] border border-[#FECACA] rounded-xl text-sm text-[#B91C1C] dark:bg-red-950/40 dark:border-red-900 dark:text-red-300 flex items-center gap-2.5"
        >
          <i className="bi bi-exclamation-circle-fill flex-shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {loading ? (
        <DashboardSkeleton />
      ) : (
        <>
          {/* KPI Summary Cards */}
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-4">
            <StatCard
              label="Total Documents"
              value={stats.totalDocuments}
              icon="bi bi-collection"
              iconStyle="text-[#2563EB] bg-[#EFF6FF] dark:text-blue-400 dark:bg-blue-950/60"
            />
            <StatCard
              label="Pending Documents"
              value={stats.pendingDocuments}
              icon="bi bi-clock"
              iconStyle="text-[#475569] bg-[#F1F5F9] dark:text-slate-300 dark:bg-slate-800"
            />
            <StatCard
              label="Processing Documents"
              value={stats.processingDocuments}
              icon="bi bi-arrow-repeat"
              iconStyle="text-[#1D4ED8] bg-[#DBEAFE] dark:text-blue-400 dark:bg-blue-950/60"
            />
            <StatCard
              label="Completed Documents"
              value={stats.completedDocuments}
              icon="bi bi-check-circle"
              iconStyle="text-[#15803D] bg-[#DCFCE7] dark:text-emerald-400 dark:bg-emerald-950/60"
            />
            <StatCard
              label="Failed Documents"
              value={stats.failedDocuments}
              icon="bi bi-x-circle"
              iconStyle="text-[#B91C1C] bg-[#FEE2E2] dark:text-red-400 dark:bg-red-950/60"
            />
          </div>

          {/* Charts Section */}
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
            <div className="bg-white dark:bg-slate-900 p-6 rounded-xl shadow-xs border border-[#E2E8F0] dark:border-slate-800 lg:col-span-2 transition-all duration-200 ease-in-out hover:-translate-y-1 hover:shadow-md hover:border-slate-300 dark:hover:border-slate-700 dark:hover:shadow-lg dark:hover:shadow-black/40">
              <div className="mb-4">
                <h2 className="text-base font-semibold text-[#0F172A] dark:text-white">
                  Document Processing Status
                </h2>
                <p className="text-xs text-[#64748B] dark:text-slate-400">
                  Overview of document counts by processing stage
                </p>
              </div>
              <div className="h-64 w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart
                    data={summaryBars}
                    margin={{ top: 8, right: 12, left: -12, bottom: 0 }}
                  >
                    <CartesianGrid strokeDasharray="3 3" stroke={gridColor} vertical={false} />
                    <XAxis
                      dataKey="name"
                      tick={{ fill: axisColor, fontSize: 12 }}
                      axisLine={{ stroke: gridColor }}
                    />
                    <YAxis
                      allowDecimals={false}
                      tick={{ fill: axisColor, fontSize: 12 }}
                      axisLine={{ stroke: gridColor }}
                    />
                    <Tooltip
                      contentStyle={{
                        backgroundColor: isDark ? '#0f172a' : '#ffffff',
                        borderColor: isDark ? '#334155' : '#E2E8F0',
                        borderRadius: '0.5rem',
                        color: isDark ? '#f8fafc' : '#0F172A',
                      }}
                    />
                    <Bar dataKey="value" fill="#2563EB" radius={[6, 6, 0, 0]} maxBarSize={48} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>

            <div className="bg-white dark:bg-slate-900 p-6 rounded-xl shadow-xs border border-[#E2E8F0] dark:border-slate-800 flex flex-col transition-all duration-200 ease-in-out hover:-translate-y-1 hover:shadow-md hover:border-slate-300 dark:hover:border-slate-700 dark:hover:shadow-lg dark:hover:shadow-black/40">
              <div className="mb-3">
                <h2 className="text-base font-semibold text-[#0F172A] dark:text-white">
                  Status Distribution
                </h2>
                <p className="text-xs text-[#64748B] dark:text-slate-400">
                  Share of documents across states
                </p>
              </div>
              <div className="h-48 w-full flex-1">
                {stats.totalDocuments === 0 ? (
                  <div className="h-full flex flex-col items-center justify-center text-sm text-[#64748B] dark:text-slate-400">
                    <i className="bi bi-pie-chart text-2xl opacity-50 mb-1.5" />
                    <span>No document metrics yet</span>
                  </div>
                ) : (
                  <ResponsiveContainer width="100%" height="100%">
                    <PieChart>
                      <Pie
                        data={statusDistribution}
                        dataKey="value"
                        nameKey="name"
                        cx="50%"
                        cy="50%"
                        innerRadius={48}
                        outerRadius={76}
                        paddingAngle={2}
                      >
                        {statusDistribution.map((entry) => (
                          <Cell key={entry.name} fill={entry.fill} />
                        ))}
                      </Pie>
                      <Tooltip
                        contentStyle={{
                          backgroundColor: isDark ? '#0f172a' : '#ffffff',
                          borderColor: isDark ? '#334155' : '#E2E8F0',
                          borderRadius: '0.5rem',
                          color: isDark ? '#f8fafc' : '#0F172A',
                        }}
                      />
                    </PieChart>
                  </ResponsiveContainer>
                )}
              </div>
              <div className="grid grid-cols-2 gap-2 pt-3 border-t border-slate-100 dark:border-slate-800 text-xs">
                {statusDistribution.map((item) => (
                  <div
                    key={item.name}
                    className="flex items-center justify-between text-[#64748B] dark:text-slate-300"
                  >
                    <span className="flex items-center gap-1.5">
                      <span
                        className="w-2.5 h-2.5 rounded-full"
                        style={{ backgroundColor: item.fill }}
                      />
                      {item.name}
                    </span>
                    <span className="font-semibold text-[#0F172A] dark:text-white">
                      {item.value}
                    </span>
                  </div>
                ))}
              </div>
            </div>
          </div>

          {/* Recent Documents Table + Recent Activity */}
          <div className="grid grid-cols-1 xl:grid-cols-3 gap-6">
            <div className="bg-white dark:bg-slate-900 p-6 rounded-xl shadow-xs border border-[#E2E8F0] dark:border-slate-800 xl:col-span-2 transition-all duration-200 ease-in-out hover:-translate-y-1 hover:shadow-md hover:border-slate-300 dark:hover:border-slate-700 dark:hover:shadow-lg dark:hover:shadow-black/40">
              <div className="flex justify-between items-center mb-4">
                <div>
                  <h2 className="text-base font-semibold text-[#0F172A] dark:text-white">
                    Recent Document Uploads
                  </h2>
                  <p className="text-xs text-[#64748B] dark:text-slate-400">
                    Latest uploaded files and current extraction status
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => navigate('/documents')}
                  className="text-[#2563EB] hover:text-[#1D4ED8] dark:text-blue-400 dark:hover:text-blue-300 text-sm font-medium"
                >
                  View all →
                </button>
              </div>
              <div className="overflow-x-auto">
                <table className="w-full text-left border-collapse min-w-[600px]">
                  <thead>
                    <tr className="border-b border-[#E2E8F0] dark:border-slate-800">
                      <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                        Document Name
                      </th>
                      <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                        Category
                      </th>
                      <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                        Size
                      </th>
                      <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                        Status
                      </th>
                      <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                        Uploaded
                      </th>
                      <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400 text-right">
                        Action
                      </th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                    {recentDocuments.length === 0 ? (
                      <tr>
                        <td
                          colSpan={6}
                          className="py-10 text-center text-sm text-[#64748B] dark:text-slate-400"
                        >
                          <i className="bi bi-inbox text-2xl block mb-1.5 opacity-60" />
                          No documents uploaded yet. Upload your first document to begin.
                        </td>
                      </tr>
                    ) : (
                      recentDocuments.map((doc) => (
                        <tr
                          key={doc.id}
                          className="hover:bg-[#F8FAFC] dark:hover:bg-slate-800/50 transition-colors"
                        >
                          <td className="py-3 pr-3 font-medium text-sm text-[#0F172A] dark:text-slate-100">
                            <div className="flex items-center gap-2">
                              <i className="bi bi-file-earmark-text text-[#2563EB] dark:text-blue-400" />
                              <span className="truncate max-w-[180px]">{doc.fileName}</span>
                            </div>
                          </td>
                          <td className="py-3 pr-3">
                            <ClassificationBadge
                              requestedType={doc.requestedDocumentType}
                              detectedType={doc.detectedDocumentType}
                              confidence={doc.classificationConfidence}
                              requiresManualReview={doc.requiresManualReview}
                              reason={doc.classificationReason}
                              status={doc.status}
                              compact
                            />
                          </td>
                          <td className="py-3 pr-3 text-xs text-[#64748B] dark:text-slate-400">
                            {formatFileSize(doc.fileSize)}
                          </td>
                          <td className="py-3 pr-3">
                            <StatusBadge status={doc.status} />
                          </td>
                          <td className="py-3 pr-3 text-xs text-[#64748B] dark:text-slate-400 whitespace-nowrap">
                            {formatTimestamp(doc.uploadedAt)}
                          </td>
                          <td className="py-3 text-right">
                            <button
                              type="button"
                              onClick={() => navigate(`/documents/${doc.documentId}`)}
                              className="text-[#2563EB] hover:text-[#1D4ED8] dark:text-blue-400 dark:hover:text-blue-300 text-xs font-semibold"
                            >
                              View
                            </button>
                          </td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </div>

            {/* Processing Activity */}
            <div className="bg-white dark:bg-slate-900 p-6 rounded-xl shadow-xs border border-[#E2E8F0] dark:border-slate-800 transition-all duration-200 ease-in-out hover:-translate-y-1 hover:shadow-md hover:border-slate-300 dark:hover:border-slate-700 dark:hover:shadow-lg dark:hover:shadow-black/40">
              <div className="flex items-center justify-between mb-4">
                <div>
                  <h2 className="text-base font-semibold text-[#0F172A] dark:text-white">
                    Processing Activity
                  </h2>
                  <p className="text-xs text-[#64748B] dark:text-slate-400">
                    Latest document events
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => navigate('/history')}
                  className="text-[#2563EB] hover:text-[#1D4ED8] dark:text-blue-400 dark:hover:text-blue-300 text-xs font-medium"
                >
                  History
                </button>
              </div>

              {recentDocuments.length === 0 ? (
                <div className="py-10 text-center text-sm text-[#64748B] dark:text-slate-400">
                  <i className="bi bi-activity text-2xl opacity-50 block mb-2" />
                  No processing activity recorded yet.
                </div>
              ) : (
                <ul className="space-y-4">
                  {recentDocuments.slice(0, 5).map((doc) => (
                    <li key={`activity-${doc.id}`} className="flex items-start gap-3 text-sm">
                      <span
                        className={`mt-1.5 w-2 h-2 rounded-full flex-shrink-0 ${
                          statusDotColors[doc.status] || 'bg-[#64748B]'
                        }`}
                      />
                      <div className="min-w-0 flex-1">
                        <p className="text-[#0F172A] dark:text-slate-200 font-medium truncate">
                          {doc.fileName}
                        </p>
                        <p className="text-xs text-[#64748B] dark:text-slate-400 mt-0.5">
                          Status: <span className="font-medium">{doc.status}</span> ·{' '}
                          {formatTimestamp(doc.processedAt || doc.uploadedAt)}
                        </p>
                      </div>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </div>

          {/* Recent Failed Documents */}
          <div className="bg-white dark:bg-slate-900 p-6 rounded-xl shadow-xs border border-[#E2E8F0] dark:border-slate-800 transition-all duration-200 ease-in-out hover:-translate-y-1 hover:shadow-md hover:border-slate-300 dark:hover:border-slate-700 dark:hover:shadow-lg dark:hover:shadow-black/40">
            <div className="flex items-center justify-between mb-4">
              <div>
                <h2 className="text-base font-semibold text-[#0F172A] dark:text-white">
                  Recent Failed Documents
                </h2>
                <p className="text-xs text-[#64748B] dark:text-slate-400">
                  Documents requiring retry or review
                </p>
              </div>
              <StatusBadge status="FAILED" />
            </div>
            {failedDocuments.length === 0 ? (
              <div className="py-6 text-center text-sm text-[#64748B] dark:text-slate-400">
                <i className="bi bi-check-circle text-[#15803D] dark:text-emerald-400 mr-1.5" />
                No recent failed documents.
              </div>
            ) : (
              <div className="divide-y divide-slate-100 dark:divide-slate-800">
                {failedDocuments.map((doc) => (
                  <div
                    key={`failed-${doc.id}`}
                    className="py-3 flex flex-col sm:flex-row sm:items-center justify-between gap-3"
                  >
                    <div className="min-w-0">
                      <p className="text-sm font-medium text-[#0F172A] dark:text-white truncate">
                        {doc.fileName}
                      </p>
                      <p className="text-xs text-[#B91C1C] dark:text-red-400 mt-0.5">
                        {doc.errorMessage || 'Processing failed'} · Retries: {doc.retryCount}
                      </p>
                    </div>
                    <div className="flex items-center gap-2 flex-shrink-0">
                      <button
                        type="button"
                        onClick={() => handleRetryFailed(doc.documentId)}
                        className="px-3 py-1.5 rounded-lg text-xs font-medium bg-[#FEF3C7] text-[#B45309] border border-[#FDE68A] hover:bg-amber-200/70 transition-colors"
                      >
                        Retry
                      </button>
                      <button
                        type="button"
                        onClick={() => navigate(`/documents/${doc.documentId}`)}
                        className="px-3 py-1.5 rounded-lg text-xs font-medium border border-[#E2E8F0] dark:border-slate-700 text-[#0F172A] dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors"
                      >
                        Inspect
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </>
      )}
    </div>
  )
}

const StatCard = ({
  label,
  value,
  icon,
  iconStyle,
}: {
  label: string
  value: number
  icon: string
  iconStyle: string
}) => {
  return (
    <div className="bg-white dark:bg-slate-900 p-5 rounded-xl shadow-xs border border-[#E2E8F0] dark:border-slate-800 transition-all duration-200 ease-in-out hover:-translate-y-1 hover:shadow-md hover:border-slate-300 dark:hover:border-slate-700 dark:hover:shadow-lg dark:hover:shadow-black/40">
      <div className="flex items-center justify-between gap-3">
        <div>
          <p className="text-xs font-medium text-[#64748B] dark:text-slate-400">{label}</p>
          <p className="text-2xl font-bold text-[#0F172A] dark:text-white mt-1">{value}</p>
        </div>
        <div className={`w-10 h-10 rounded-lg flex items-center justify-center text-lg ${iconStyle}`}>
          <i className={icon} />
        </div>
      </div>
    </div>
  )
}
