import { useState, useEffect, useCallback } from 'react'
import { useNavigate } from 'react-router-dom'
import { documentApi } from '../api'
import type { DocumentResponse } from '../api'

export const History = () => {
  const navigate = useNavigate()
  const [documents, setDocuments] = useState<DocumentResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const loadHistory = useCallback(async () => {
    try {
      const response = await documentApi.getUserDocuments(0, 100)
      setDocuments(response.content || [])
    } catch {
      setError('Failed to load history')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    loadHistory()
  }, [loadHistory])

  const handleDownload = async (documentId: string) => {
    try {
      await documentApi.downloadDocument(documentId)
    } catch {
      setError('Failed to generate download URL')
    }
  }

  const handleRetry = async (documentId: string) => {
    try {
      await documentApi.retryDocument(documentId)
      await loadHistory()
    } catch {
      setError('Failed to retry document')
    }
  }

  if (loading) {
    return (
      <div className="py-12 flex items-center justify-center">
        <div className="text-center">
          <div className="animate-spin rounded-full h-12 w-12 border-b-2 border-indigo-600 mx-auto mb-4" />
          <p className="text-gray-600">Loading history...</p>
        </div>
      </div>
    )
  }

  return (
    <div className="py-6">
      <div className="container mx-auto px-4">
        <div className="flex justify-between items-center mb-6">
          <div>
            <h1 className="text-3xl font-bold text-gray-800 mb-1">Document History</h1>
            <p className="text-gray-600">View your processing history</p>
          </div>
        </div>

        {error && (
          <div className="mb-4 p-4 bg-red-50 border border-red-200 rounded-lg text-sm text-red-700">
            {error}
          </div>
        )}

        <div className="bg-white p-6 rounded-lg shadow-sm border border-gray-100">
          {documents.length === 0 ? (
            <div className="text-center py-12">
              <i className="bi bi-clock-history fs-4 text-gray-400 mb-3" />
              <p className="text-gray-500 text-lg">No history available</p>
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-gray-200">
                    <th className="pb-3 text-sm font-medium text-gray-600">Document Name</th>
                    <th className="pb-3 text-sm font-medium text-gray-600">Status</th>
                    <th className="pb-3 text-sm font-medium text-gray-600">Uploaded</th>
                    <th className="pb-3 text-sm font-medium text-gray-600">Processed</th>
                    <th className="pb-3 text-sm font-medium text-gray-600">Retry Count</th>
                    <th className="pb-3 text-sm font-medium text-gray-600">Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {documents.map((doc) => (
                    <tr key={doc.id} className="border-b border-gray-100 hover:bg-gray-50">
                      <td className="py-3">{doc.fileName}</td>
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
                      <td className="py-3 text-sm text-gray-600">{doc.processedAt || '-'}</td>
                      <td className="py-3 text-sm text-gray-600">{doc.retryCount}</td>
                      <td className="py-3 flex space-x-3">
                        {doc.status === 'COMPLETED' && (
                          <button
                            type="button"
                            className="text-green-600 hover:text-green-700 text-sm font-medium"
                            onClick={() => handleDownload(doc.documentId)}
                          >
                            Download
                          </button>
                        )}
                        {doc.status === 'FAILED' && (
                          <button
                            type="button"
                            className="text-amber-600 hover:text-amber-700 text-sm font-medium"
                            onClick={() => handleRetry(doc.documentId)}
                          >
                            Retry
                          </button>
                        )}
                        <button
                          type="button"
                          className="text-indigo-600 hover:text-indigo-700 text-sm font-medium"
                          onClick={() => navigate(`/documents/${doc.documentId}`)}
                        >
                          Details
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </div>
    </div>
  )
}
