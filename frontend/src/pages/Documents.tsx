import { useState, useEffect } from 'react'
import { useNavigate } from 'react-router-dom'
import { documentApi } from '../api'
import type { DocumentResponse } from '../api'

export const Documents = () => {
  const navigate = useNavigate()
  const [documents, setDocuments] = useState<DocumentResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [searchTerm, setSearchTerm] = useState('')
  const [error, setError] = useState('')

  useEffect(() => {
    const loadDocuments = async () => {
      try {
        const response = await documentApi.getUserDocuments(0, 50)
        setDocuments(response.content || [])
      } catch {
        setError('Failed to load documents')
      } finally {
        setLoading(false)
      }
    }

    loadDocuments()
  }, [])

  const filteredDocuments = documents.filter((doc) =>
    doc.fileName.toLowerCase().includes(searchTerm.toLowerCase())
  )

  const handleDelete = async (id: string) => {
    if (!window.confirm('Are you sure you want to delete this document?')) return

    try {
      await documentApi.deleteDocument(id)
      setDocuments((prev) => prev.filter((d) => d.documentId !== id))
    } catch {
      setError('Failed to delete document')
    }
  }

  if (loading) {
    return (
      <div className="py-12 flex items-center justify-center">
        <div className="text-center">
          <div className="animate-spin rounded-full h-12 w-12 border-b-2 border-indigo-600 mx-auto mb-4" />
          <p className="text-gray-600">Loading documents...</p>
        </div>
      </div>
    )
  }

  return (
    <div className="py-6">
      <div className="container mx-auto px-4">
        <div className="flex justify-between items-center mb-6">
          <div>
            <h1 className="text-3xl font-bold text-gray-800 mb-1">All Documents</h1>
            <p className="text-gray-600">Manage your uploaded documents</p>
          </div>
        </div>

        {error && (
          <div className="mb-4 p-4 bg-red-50 border border-red-200 rounded-lg text-sm text-red-700">
            {error}
          </div>
        )}

        <div className="bg-white p-6 rounded-lg shadow-sm border border-gray-100">
          <div className="flex items-center justify-between mb-6">
            <input
              type="text"
              placeholder="Search documents..."
              value={searchTerm}
              onChange={(e) => setSearchTerm(e.target.value)}
              className="w-full md:w-1/2 px-4 py-2 border border-gray-300 rounded-md focus:outline-none focus:ring-2 focus:ring-indigo-500"
            />
          </div>

          {filteredDocuments.length === 0 ? (
            <div className="text-center py-12">
              <i className="bi bi-inbox fs-4 text-gray-400 mb-3" />
              <p className="text-gray-500 text-lg">No documents found</p>
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-gray-200">
                    <th className="pb-3 text-sm font-medium text-gray-600">Document ID</th>
                    <th className="pb-3 text-sm font-medium text-gray-600">File Name</th>
                    <th className="pb-3 text-sm font-medium text-gray-600">Type</th>
                    <th className="pb-3 text-sm font-medium text-gray-600">Size</th>
                    <th className="pb-3 text-sm font-medium text-gray-600">Status</th>
                    <th className="pb-3 text-sm font-medium text-gray-600">Uploaded</th>
                    <th className="pb-3 text-sm font-medium text-gray-600">Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {filteredDocuments.map((doc) => (
                    <tr key={doc.id} className="border-b border-gray-100 hover:bg-gray-50">
                      <td className="py-3 text-sm text-gray-600">{doc.documentId}</td>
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
                      <td className="py-3 flex space-x-3">
                        <button
                          type="button"
                          className="text-indigo-600 hover:text-indigo-700 text-sm font-medium"
                          onClick={() => navigate(`/documents/${doc.documentId}`)}
                        >
                          View
                        </button>
                        <button
                          type="button"
                          className="text-red-500 hover:text-red-700 text-sm font-medium"
                          onClick={() => handleDelete(doc.documentId)}
                        >
                          Delete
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
