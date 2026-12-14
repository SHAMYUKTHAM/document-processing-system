import { useState, useEffect, useCallback } from 'react'
import { BarChart, Bar, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer } from 'recharts'
import { adminApi } from '../api'
import type { DocumentResponse } from '../api'
import type { AdminMonitoringResponse, User } from '../types'
import { useTheme } from '../hooks/useTheme'

interface AdminStatsState {
  totalUsers: number
  totalDocuments: number
  pendingDocuments: number
  processingDocuments: number
  completedDocuments: number
  failedDocuments: number
}

const formatTimestamp = (value?: string | null): string => {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '—' : date.toLocaleString()
}

export const AdminDashboard = () => {
  const { isDark } = useTheme()
  const [users, setUsers] = useState<User[]>([])
  const [documents, setDocuments] = useState<DocumentResponse[]>([])
  const [stats, setStats] = useState<AdminStatsState>({
    totalUsers: 0,
    totalDocuments: 0,
    pendingDocuments: 0,
    processingDocuments: 0,
    completedDocuments: 0,
    failedDocuments: 0,
  })
  const [monitoring, setMonitoring] = useState<AdminMonitoringResponse | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const loadAdminData = useCallback(async () => {
    try {
      const [usersRes, docsRes, statsRes, monitoringRes] = await Promise.all([
        adminApi.getUsers(),
        adminApi.getAllDocuments(),
        adminApi.getStatistics(),
        adminApi.getMonitoringSnapshot().catch(() => null),
      ])
      setUsers(usersRes || [])
      setDocuments(docsRes || [])
      setMonitoring(monitoringRes)
      setStats({
        totalUsers: statsRes?.totalUsers ?? usersRes?.length ?? 0,
        totalDocuments: statsRes?.totalDocuments ?? docsRes?.length ?? 0,
        pendingDocuments:
          statsRes?.pendingDocuments ?? docsRes?.filter((d) => d.status === 'PENDING').length ?? 0,
        processingDocuments:
          statsRes?.processingDocuments ??
          docsRes?.filter((d) => d.status === 'PROCESSING').length ??
          0,
        completedDocuments:
          statsRes?.completedDocuments ??
          docsRes?.filter((d) => d.status === 'COMPLETED').length ??
          0,
        failedDocuments:
          statsRes?.failedDocuments ?? docsRes?.filter((d) => d.status === 'FAILED').length ?? 0,
      })
      setError('')
    } catch {
      setError('Failed to load admin data. Ensure you are signed in as an ADMIN.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    loadAdminData()
  }, [loadAdminData])

  const handleRetry = async (id: string) => {
    try {
      await adminApi.retryDocument(id)
      await loadAdminData()
    } catch {
      setError('Failed to retry document')
    }
  }

  if (loading) {
    return (
      <div className="py-16 flex items-center justify-center">
        <div className="text-center">
          <div className="animate-spin rounded-full h-10 w-10 border-2 border-blue-600 border-t-transparent mx-auto mb-3" />
          <p className="text-sm text-slate-500 dark:text-slate-400">Loading admin dashboard...</p>
        </div>
      </div>
    )
  }

  const axisColor = isDark ? '#94a3b8' : '#64748b'
  const gridColor = isDark ? '#1e293b' : '#e2e8f0'
  const failedDocs = documents.filter((d) => d.status === 'FAILED')
  const dlqCount =
    monitoring?.dlqCount ?? failedDocs.filter((d) => Boolean(d.dlqMoved)).length
  const scheduledRetryCount =
    monitoring?.scheduledRetryCount ?? failedDocs.filter((d) => Boolean(d.nextRetryAt)).length

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl sm:text-3xl font-bold tracking-tight text-slate-900 dark:text-white">
          Admin Dashboard
        </h1>
        <p className="text-sm text-slate-500 dark:text-slate-400 mt-1">
          System overview and operational pipeline health ({users.length} users)
        </p>
      </div>

      {error && (
        <div className="p-4 bg-red-50 dark:bg-red-950/40 border border-red-200 dark:border-red-900 rounded-xl text-sm text-red-700 dark:text-red-300">
          {error}
        </div>
      )}

      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-4">
        <StatCard
          label="Total Users"
          value={stats.totalUsers}
          icon="bi bi-people"
          color="text-blue-600 bg-blue-50 dark:text-blue-400 dark:bg-blue-950/60"
        />
        <StatCard
          label="Total Documents"
          value={stats.totalDocuments}
          icon="bi bi-collection"
          color="text-blue-600 bg-sky-50 dark:text-sky-400 dark:bg-sky-950/60"
        />
        <StatCard
          label="Processing"
          value={stats.processingDocuments}
          icon="bi bi-cpu"
          color="text-indigo-600 bg-indigo-50 dark:text-indigo-400 dark:bg-indigo-950/60"
        />
        <StatCard
          label="Scheduled Retries"
          value={scheduledRetryCount}
          icon="bi bi-arrow-repeat"
          color="text-amber-600 bg-amber-50 dark:text-amber-400 dark:bg-amber-950/60"
        />
        <StatCard
          label="Failed / DLQ"
          value={dlqCount > 0 ? dlqCount : stats.failedDocuments}
          icon="bi bi-x-circle"
          color="text-red-600 bg-red-50 dark:text-red-400 dark:bg-red-950/60"
        />
      </div>

      {monitoring?.metrics && Object.keys(monitoring.metrics).length > 0 && (
        <div className="bg-white dark:bg-slate-900 p-4 rounded-xl shadow-xs border border-slate-200 dark:border-slate-800">
          <h2 className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400 mb-3">
            Worker & Queue Counters (Current Node)
          </h2>
          <div className="grid grid-cols-2 sm:grid-cols-4 lg:grid-cols-5 gap-3 text-xs">
            <div className="rounded-lg bg-slate-50 dark:bg-slate-800/60 p-2.5">
              <span className="text-slate-500 dark:text-slate-400 block">Upload Events</span>
              <span className="font-semibold text-slate-900 dark:text-white">
                {monitoring.metrics.uploadEventsReceived ?? 0}
              </span>
            </div>
            <div className="rounded-lg bg-slate-50 dark:bg-slate-800/60 p-2.5">
              <span className="text-slate-500 dark:text-slate-400 block">Events Rejected</span>
              <span className="font-semibold text-slate-900 dark:text-white">
                {monitoring.metrics.uploadEventsRejected ?? 0}
              </span>
            </div>
            <div className="rounded-lg bg-slate-50 dark:bg-slate-800/60 p-2.5">
              <span className="text-slate-500 dark:text-slate-400 block">Textract Started</span>
              <span className="font-semibold text-slate-900 dark:text-white">
                {monitoring.metrics.textractJobsStarted ?? 0}
              </span>
            </div>
            <div className="rounded-lg bg-slate-50 dark:bg-slate-800/60 p-2.5">
              <span className="text-slate-500 dark:text-slate-400 block">Retries Triggered</span>
              <span className="font-semibold text-slate-900 dark:text-white">
                {monitoring.metrics.retriesTriggered ?? 0}
              </span>
            </div>
            <div className="rounded-lg bg-slate-50 dark:bg-slate-800/60 p-2.5">
              <span className="text-slate-500 dark:text-slate-400 block">DLQ Messages</span>
              <span className="font-semibold text-slate-900 dark:text-white">
                {monitoring.metrics.dlqMessagesReceived ?? 0}
              </span>
            </div>
          </div>
        </div>
      )}

      <div className="bg-white dark:bg-slate-900 p-6 rounded-xl shadow-xs border border-slate-200 dark:border-slate-800">
        <h2 className="text-base font-semibold text-slate-900 dark:text-white mb-4">
          System Activity
        </h2>
        <div className="h-64 w-full">
          <ResponsiveContainer width="100%" height="100%">
            <BarChart
              data={[
                { name: 'Users', value: stats.totalUsers },
                { name: 'Documents', value: stats.totalDocuments },
                { name: 'Pending', value: stats.pendingDocuments },
                { name: 'Processing', value: stats.processingDocuments },
                { name: 'Completed', value: stats.completedDocuments },
                { name: 'Failed', value: stats.failedDocuments },
              ]}
            >
              <CartesianGrid strokeDasharray="3 3" stroke={gridColor} vertical={false} />
              <XAxis dataKey="name" tick={{ fill: axisColor, fontSize: 12 }} axisLine={{ stroke: gridColor }} />
              <YAxis allowDecimals={false} tick={{ fill: axisColor, fontSize: 12 }} axisLine={{ stroke: gridColor }} />
              <Tooltip
                contentStyle={{
                  backgroundColor: isDark ? '#0f172a' : '#ffffff',
                  borderColor: isDark ? '#334155' : '#e2e8f0',
                  borderRadius: '0.5rem',
                  color: isDark ? '#f8fafc' : '#0f172a',
                }}
              />
              <Bar dataKey="value" fill="#2563eb" radius={[6, 6, 0, 0]} maxBarSize={48} />
            </BarChart>
          </ResponsiveContainer>
        </div>
      </div>

      <div className="bg-white dark:bg-slate-900 p-6 rounded-xl shadow-xs border border-slate-200 dark:border-slate-800">
        <h2 className="text-base font-semibold text-slate-900 dark:text-white mb-4">
          Failed & Attention Documents ({failedDocs.length})
        </h2>
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse min-w-[780px]">
            <thead>
              <tr className="border-b border-slate-200 dark:border-slate-800">
                <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Document / Job ID
                </th>
                <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  File Name
                </th>
                <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Status / Flags
                </th>
                <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Error
                </th>
                <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Retries / Next Retry
                </th>
                <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400 text-right">
                  Action
                </th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {failedDocs.length === 0 ? (
                <tr>
                  <td colSpan={6} className="py-6 text-center text-sm text-slate-500 dark:text-slate-400">
                    No failed documents or DLQ items.
                  </td>
                </tr>
              ) : (
                failedDocs.map((doc) => (
                  <tr key={doc.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/50">
                    <td className="py-3 pr-3 text-xs font-mono text-slate-600 dark:text-slate-400">
                      <div>{doc.documentId}</div>
                      {doc.textractJobId && (
                        <div className="text-[11px] text-slate-400 truncate max-w-[160px]" title={doc.textractJobId}>
                          Job: {doc.textractJobId}
                        </div>
                      )}
                    </td>
                    <td className="py-3 pr-3 text-sm font-medium text-slate-900 dark:text-slate-100">
                      {doc.fileName}
                    </td>
                    <td className="py-3 pr-3 text-xs space-y-1">
                      <span className="inline-flex items-center px-2 py-0.5 rounded-full font-medium bg-red-100 text-red-700 dark:bg-red-950/60 dark:text-red-300">
                        {doc.status}
                      </span>
                      {doc.dlqMoved && (
                        <span className="ml-1.5 inline-flex items-center px-2 py-0.5 rounded-full font-medium bg-rose-100 text-rose-800 dark:bg-rose-950/70 dark:text-rose-300">
                          DLQ
                        </span>
                      )}
                      {doc.extractionStatus && (
                        <span className="ml-1.5 inline-flex items-center px-2 py-0.5 rounded-full font-medium bg-slate-100 text-slate-700 dark:bg-slate-800 dark:text-slate-300">
                          Ext: {doc.extractionStatus}
                        </span>
                      )}
                    </td>
                    <td className="py-3 pr-3 text-xs text-slate-600 dark:text-slate-400 max-w-[260px] break-words">
                      {doc.errorMessage || 'Unknown error'}
                    </td>
                    <td className="py-3 pr-3 text-xs text-slate-600 dark:text-slate-400">
                      <div>
                        Retries: {doc.retryCount} · Attempts: {doc.processingAttempts ?? 0}
                      </div>
                      <div className="text-[11px] text-slate-400">
                        Next: {formatTimestamp(doc.nextRetryAt)}
                      </div>
                    </td>
                    <td className="py-3 text-right">
                      <button
                        type="button"
                        className="px-2.5 py-1 text-xs font-medium bg-amber-100 text-amber-800 dark:bg-amber-950/60 dark:text-amber-300 rounded-md hover:bg-amber-200 dark:hover:bg-amber-900/60"
                        onClick={() => handleRetry(doc.documentId)}
                      >
                        Retry
                      </button>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  )
}

const StatCard = ({
  label,
  value,
  icon,
  color,
}: {
  label: string
  value: number
  icon: string
  color: string
}) => {
  return (
    <div className="bg-white dark:bg-slate-900 p-5 rounded-xl shadow-xs border border-slate-200 dark:border-slate-800">
      <div className="flex items-center justify-between">
        <div>
          <p className="text-xs font-medium text-slate-500 dark:text-slate-400">{label}</p>
          <p className="text-2xl font-bold text-slate-900 dark:text-white mt-1">{value}</p>
        </div>
        <div className={`w-10 h-10 rounded-lg flex items-center justify-center text-lg ${color}`}>
          <i className={icon} />
        </div>
      </div>
    </div>
  )
}
