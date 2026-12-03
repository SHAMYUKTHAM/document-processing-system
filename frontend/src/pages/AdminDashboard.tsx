import { useState, useEffect, useCallback } from 'react'
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer } from 'recharts'
import { adminApi } from '../api'
import type { DocumentResponse } from '../api'
import type { User } from '../types'

interface AdminStatsState {
  totalUsers: number
  totalDocuments: number
  pendingDocuments: number
  processingDocuments: number
  completedDocuments: number
  failedDocuments: number
}

export const AdminDashboard = () => {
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
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const loadAdminData = useCallback(async () => {
    try {
      const [usersRes, docsRes, statsRes] = await Promise.all([
        adminApi.getUsers(),
        adminApi.getAllDocuments(),
        adminApi.getStatistics(),
      ])
      setUsers(usersRes || [])
      setDocuments(docsRes || [])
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
      <div className="py-12 flex items-center justify-center">
        <div className="text-center">
          <div className="animate-spin rounded-full h-12 w-12 border-b-2 border-indigo-600 mx-auto mb-4" />
          <p className="text-gray-600">Loading admin dashboard...</p>
        </div>
      </div>
    )
  }

  return (
    <div className="py-6">
      <div className="container mx-auto px-4">
        <div className="flex justify-between items-center mb-6">
          <div>
            <h1 className="text-3xl font-bold text-gray-800 mb-1">Admin Dashboard</h1>
            <p className="text-gray-600">System overview and management ({users.length} users)</p>
          </div>
        </div>

        {error && (
          <div className="mb-6 p-4 bg-red-50 border border-red-200 rounded-lg text-sm text-red-700">
            {error}
          </div>
        )}

        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4 mb-6">
          <StatCard
            label="Total Users"
            value={stats.totalUsers}
            icon="bi bi-people"
            color="text-blue-600 bg-blue-50 border-blue-200"
          />
          <StatCard
            label="Total Documents"
            value={stats.totalDocuments}
            icon="bi bi-collection"
            color="text-indigo-600 bg-indigo-50 border-indigo-200"
          />
          <StatCard
            label="Failed"
            value={stats.failedDocuments}
            icon="bi bi-x-circle"
            color="text-red-600 bg-red-50 border-red-200"
          />
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6 mb-6">
          <div className="bg-white p-6 rounded-lg shadow-sm lg:col-span-2">
            <h2 className="text-lg font-semibold text-gray-800 mb-4">System Activity</h2>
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
                  <XAxis dataKey="name" />
                  <YAxis allowDecimals={false} />
                  <Tooltip />
                  <Bar dataKey="value" fill="#4f46e5" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>
        </div>

        <div className="bg-white p-6 rounded-lg shadow-sm">
          <h2 className="text-lg font-semibold text-gray-800 mb-4">Failed Documents</h2>
          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="border-b border-gray-200">
                  <th className="pb-3 text-sm font-medium text-gray-600">Document ID</th>
                  <th className="pb-3 text-sm font-medium text-gray-600">File Name</th>
                  <th className="pb-3 text-sm font-medium text-gray-600">Error</th>
                  <th className="pb-3 text-sm font-medium text-gray-600">Retry Count</th>
                  <th className="pb-3 text-sm font-medium text-gray-600">Action</th>
                </tr>
              </thead>
              <tbody>
                {documents
                  .filter((d) => d.status === 'FAILED')
                  .map((doc) => (
                    <tr key={doc.id} className="border-b border-gray-100">
                      <td className="py-3">{doc.documentId}</td>
                      <td className="py-3">{doc.fileName}</td>
                      <td className="py-3 text-sm text-gray-600">
                        {doc.errorMessage || 'Unknown error'}
                      </td>
                      <td className="py-3 text-sm text-gray-600">{doc.retryCount}</td>
                      <td className="py-3">
                        <button
                          type="button"
                          className="px-2 py-1 text-xs bg-amber-100 text-amber-700 rounded hover:bg-amber-200"
                          onClick={() => handleRetry(doc.documentId)}
                        >
                          Retry
                        </button>
                      </td>
                    </tr>
                  ))}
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
