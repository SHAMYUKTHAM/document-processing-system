import { useState, useEffect } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { documentApi } from '../api'
import type { DocumentResponse } from '../api'
import type { DocumentResultResponse } from '../types'

export const DocumentDetail = () => {
  const { documentId } = useParams<{ documentId: string }>()
  const navigate = useNavigate()
  const [doc, setDoc] = useState<DocumentResponse | null>(null)
  const [result, setResult] = useState<DocumentResultResponse | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    const loadDetail = async () => {
      if (!documentId) return
      try {
        const docData = await documentApi.getDocument(documentId)
        setDoc(docData)
        if (docData.status === 'COMPLETED') {
          try {
            const resData = await documentApi.getDocumentResult(documentId)
            setResult(resData)
          } catch {
            // Result may not be populated yet
          }
        }
      } catch {
        setError('Failed to load document details')
      } finally {
        setLoading(false)
      }
    }

    loadDetail()
  }, [documentId])

  if (loading) {
    return (
      <div className="py-12 flex items-center justify-center">
        <p className="text-gray-600">Loading document details...</p>
      </div>
    )
  }

  return (
    <div className="py-6">
      <div className="container mx-auto px-4 max-w-4xl">
        <button
          type="button"
          onClick={() => navigate('/documents')}
          className="mb-4 text-sm text-indigo-600 hover:text-indigo-700 font-medium"
        >
          ← Back to Documents
        </button>

        {error && (
          <div className="mb-4 p-4 bg-red-50 border border-red-200 rounded-lg text-sm text-red-700">
            {error}
          </div>
        )}

        {doc && (
          <div className="bg-white p-6 rounded-lg shadow-sm border border-gray-100 space-y-6">
            <div className="flex justify-between items-start">
              <div>
                <h1 className="text-2xl font-bold text-gray-800">{doc.fileName}</h1>
                <p className="text-sm text-gray-500 mt-1">ID: {doc.documentId}</p>
              </div>
              <button
                type="button"
                onClick={() => documentApi.downloadDocument(doc.documentId)}
                className="px-4 py-2 text-sm font-medium text-white bg-indigo-600 rounded-md hover:bg-indigo-700"
              >
                Download
              </button>
            </div>

            <div className="grid grid-cols-2 md:grid-cols-4 gap-4 text-sm">
              <div>
                <span className="text-gray-500 block">Status</span>
                <span className="font-medium text-gray-800">{doc.status}</span>
              </div>
              <div>
                <span className="text-gray-500 block">Type</span>
                <span className="font-medium text-gray-800">{doc.fileType}</span>
              </div>
              <div>
                <span className="text-gray-500 block">Size</span>
                <span className="font-medium text-gray-800">
                  {((doc.fileSize || 0) / 1024 / 1024).toFixed(2)} MB
                </span>
              </div>
              <div>
                <span className="text-gray-500 block">Retries</span>
                <span className="font-medium text-gray-800">{doc.retryCount}</span>
              </div>
            </div>

            {doc.errorMessage && (
              <div className="p-3 bg-red-50 border border-red-100 rounded text-sm text-red-700">
                Error: {doc.errorMessage}
              </div>
            )}

            <div>
              <h2 className="text-lg font-semibold text-gray-800 mb-2">Extracted Text</h2>
              <pre className="p-4 bg-gray-50 border border-gray-200 rounded text-sm text-gray-800 whitespace-pre-wrap min-h-[120px]">
                {result?.extractedText || 'No extracted text available yet.'}
              </pre>
            </div>
          </div>
        )}
      </div>
    </div>
  )
}
