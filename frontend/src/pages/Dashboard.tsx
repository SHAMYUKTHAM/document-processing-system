import { useState, useEffect } from 'react'
import { useNavigate } from 'react-router-dom'
import { BarChart, Bar, XAxis, YAxis, ResponsiveContainer, PieChart, Pie, Cell, Tooltip } from 'recharts'
import { dashboardApi } from '../api'
import type { DocumentResponse } from '../api'
import type { DashboardStats } from '../types'
import { useAuth } from '../hooks/useAuth'

export const Dashboard = () => {
  const { user } = useAuth()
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

  useEffect(() => {
    const loadData = async () => {
      try {
        const [statsData, recentData] = await Promise.all([
          dashboardApi.getStatistics(),
          dashboardApi.getRecentDocuments(),
        ])
        setStats(statsData)
        setRecentDocuments(recentData || [])
      } catch {
        setError('Failed to load dashboard data. Ensure the backend server is running.')
      } finally {
        setLoading(false)
      }
    }

    loadData()
  }, [])

  const statusDistribution = [
    { name: 'Completed', value: stats.completedDocuments, fill: '#22c55e' },
    { name: 'Pending', value: stats.pendingDocuments, fill: '#f59e0b' },
    { name: 'Processing', value: stats.processingDocuments, fill: '#3b82f6' },
    { name: 'Failed', value: stats.failedDocuments, fill: '#ef4444' },
  ]

  const summaryBars = [
    { name: 'Total', value: stats.totalDocuments },
    { name: 'Pending', value: stats.pendingDocuments },
    { name: 'Processing', value: stats.processingDocuments },
    { name: 'Completed', value: stats.completedDocuments },
    { name: 'Failed', value: stats.failedDocuments },
  ]

  return (
    <div className="py-6">
      <div className="container mx-auto px-4">
        <div className="flex justify-between items-center mb-6">
          <div>
            <h1 className="text-3xl font-bold text-gray-800 mb-1">Dashboard</h1>
            <p className="text-gray-600">Welcome back, {user?.name || 'User'}</p>
          </div>
          <button
            type="button"
            onClick={() => navigate('/upload')}
            className="px-4 py-2 rounded-md text-sm font-medium text-white bg-indigo-600 hover:bg-indigo-700 transition-colors"
          >
            + Upload Document
          </button>
        </div>

        {error && (
          <div className="mb-6 p-4 bg-red-50 border border-red-200 rounded-lg text-sm text-red-700">
            {error}
          </div>
        )}

        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-4 mb-6">
          <StatCard
            label="Total Documents"
            value={stats.totalDocuments}
            icon="bi bi-collection"
            color="text-indigo-600 bg-indigo-50 border-indigo-200"
          />
          <StatCard
            label="Pending"
            value={stats.pendingDocuments}
            icon="bi bi-clock"
            color="text-amber-600 bg-amber-50 border-amber-200"
          />
          <StatCard
            label="Processing"
            value={stats.processingDocuments}
            icon="bi bi-arrow-repeat"
            color="text-blue-600 bg-blue-50 border-blue-200"
          />
          <StatCard
            label="Completed"
            value={stats.completedDocuments}
            icon="bi bi-check-circle"
            color="text-emerald-600 bg-emerald-50 border-emerald-200"
          />
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6 mb-6">
          <div className="bg-white p-6 rounded-lg shadow-sm lg:col-span-2">
            <h2 className="text-lg font-semibold text-gray-800 mb-4">Document Breakdown</h2>
            <div className="h-64 w-full">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={summaryBars}>
                  <XAxis dataKey="name" />
                  <YAxis allowDecimals={false} />
                  <Tooltip />
                  <Bar dataKey="value" fill="#4f46e5" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>
          <div className="bg-white p-6 rounded-lg shadow-sm">
            <h2 className="text-lg font-semibold text-gray-800 mb-4">Status Distribution</h2>
            <div className="h-64 w-full">
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie
                    data={statusDistribution}
                    dataKey="value"
                    nameKey="name"
                    cx="50%"
                    cy="50%"
                    outerRadius={80}
                    label
                  >
                    {statusDistribution.map((entry) => (
                      <Cell key={entry.name} fill={entry.fill} />
                    ))}
                  </Pie>
                  <Tooltip />
                </PieChart>
              </ResponsiveContainer>
            </div>
          </div>
        </div>

        <div className="bg-white p-6 rounded-lg shadow-sm">
          <div className="flex justify-between items-center mb-4">
            <h2 className="text-lg font-semibold text-gray-800">Recent Documents</h2>
            <button
              type="button"
              onClick={() => navigate('/documents')}
              className="text-indigo-600 hover:text-indigo-700 text-sm font-medium"
            >
              View all
            </button>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="border-b border-gray-200">
                  <th className="pb-3 text-sm font-medium text-gray-600">Document Name</th>
                  <th className="pb-3 text-sm font-medium text-gray-600">Type</th>
                  <th className="pb-3 text-sm font-medium text-gray-600">Size</th>
                  <th className="pb-3 text-sm font-medium text-gray-600">Status</th>
                  <th className="pb-3 text-sm font-medium text-gray-600">Uploaded</th>
                  <th className="pb-3 text-sm font-medium text-gray-600">Actions</th>
                </tr>
              </thead>
              <tbody>
                {loading || recentDocuments.length === 0 ? (
                  <tr>
                    <td colSpan={6} className="p-4 text-center text-gray-500">
                      {loading ? 'Loading...' : 'No documents uploaded yet.'}
                    </td>
                  </tr>
                ) : (
                  recentDocuments.map((doc) => (
                    <tr key={doc.id} className="border-b border-gray-100 hover:bg-gray-50">
                      <td className="py-3">{doc.fileName}</td>
                      <td className="py-3 text-sm text-gray-600">{doc.fileType}</td>
                      <td className="py-3 text-sm text-gray-600">
                        {((doc.fileSize || 0) / 1024 / 1024).toFixed(2)} MB
                      </td>
                      <td className="py-3">
                        <span
                          className={`px-2 py-1 rounded-full text-xs font-medium capitalize ${
                            doc.status === 'COMPLETED'
                              ? 'bg-green-100 text-green-600'
                              : doc.status === 'PROCESSING'
                                ? 'bg-blue-100 text-blue-600'
                                : doc.status === 'PENDING'
                                  ? 'bg-amber-100 text-amber-600'
                                  : 'bg-red-100 text-red-600'
                          }`}
                        >
                          {doc.status.charAt(0).toLowerCase() + doc.status.slice(1)}
                        </span>
                      </td>
                      <td className="py-3 text-sm text-gray-600">{doc.uploadedAt}</td>
                      <td className="py-3">
                        <button
                          type="button"
                          onClick={() => navigate(`/documents/${doc.documentId}`)}
                          className="text-indigo-600 hover:text-indigo-700 text-sm font-medium"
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
    <div className="bg-white p-4 rounded-lg shadow-sm border border-gray-100">
      <div className="flex items-center justify-between">
        <div>
          <p className="text-sm text-gray-500 mb-1">{label}</p>
          <p className="text-2xl font-bold text-gray-800">{value}</p>
        </div>
        <div className={`w-8 h-8 rounded-full flex items-center justify-center ${color}`}>
          <i className={icon} />
        </div>
      </div>
    </div>
  )
}
