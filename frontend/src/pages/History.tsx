import { useState, useEffect, useCallback } from 'react'
import { useNavigate } from 'react-router-dom'
import { documentApi } from '../api'
import type { DocumentResponse } from '../api'
import { useToast } from '../hooks/useToast'
import { StatusBadge } from '../components/ui/StatusBadge'
import { ClassificationBadge } from '../components/ui/ClassificationBadge'
import { TableSkeleton } from '../components/ui/Skeleton'
import { extractApiErrorMessage, formatTimestamp } from '../utils/format'

const getActivitySummary = (doc: DocumentResponse) => {
  switch (doc.status) {
    case 'COMPLETED':
      return {
        activity: 'Text Extraction Completed',
        previous: 'Processing',
        result: 'Extracted content stored',
      }
    case 'PROCESSING':
      return {
        activity: 'Processing Started',
        previous: 'Pending',
        result: 'Extraction in progress',
      }
    case 'FAILED':
      return {
        activity: 'Processing Failed',
        previous: 'Processing',
        result: doc.errorMessage || 'Failed during processing',
      }
    default:
      return {
        activity: doc.retryCount > 0 ? 'Retry Queued' : 'Document Uploaded',
        previous: doc.retryCount > 0 ? 'Failed' : 'Uploaded',
        result: 'Awaiting processing worker',
      }
  }
}

const LifecycleSteps = ({ status }: { status: string }) => {
  const isFailed = status === 'FAILED'
  const stageIndex =
    status === 'COMPLETED' || isFailed ? 3 : status === 'PROCESSING' ? 2 : 1

  const steps = [
    { label: 'Uploaded', active: true },
    { label: 'Pending', active: stageIndex >= 1 },
    { label: 'Processing', active: stageIndex >= 2 },
    { label: isFailed ? 'Failed' : 'Completed', active: stageIndex >= 3, isFailed },
  ]

  return (
    <div className="flex items-center gap-1.5 flex-wrap">
      {steps.map((step, i) => (
        <div key={step.label} className="inline-flex items-center gap-1.5">
          <span
            className={`px-2 py-0.5 rounded-md text-[11px] font-medium border ${
              step.isFailed && step.active
                ? 'bg-[#FEE2E2] text-[#B91C1C] border-[#FECACA] dark:bg-red-950/60 dark:text-red-300 dark:border-red-900'
                : step.active
                  ? 'bg-[#EFF6FF] text-[#1D4ED8] border-[#BFDBFE] dark:bg-blue-950/60 dark:text-blue-300 dark:border-blue-900'
                  : 'bg-[#F1F5F9] text-[#64748B] border-[#E2E8F0] dark:bg-slate-800 dark:text-slate-400 dark:border-slate-700'
            }`}
          >
            {step.label}
          </span>
          {i < steps.length - 1 && (
            <i className="bi bi-arrow-right text-[10px] text-[#64748B]" />
          )}
        </div>
      ))}
    </div>
  )
}

export const History = () => {
  const navigate = useNavigate()
  const toast = useToast()
  const [documents, setDocuments] = useState<DocumentResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [searchTerm, setSearchTerm] = useState('')
  const [statusFilter, setStatusFilter] = useState('ALL')

  const loadHistory = useCallback(async () => {
    try {
      const response = await documentApi.getUserDocuments(0, 100)
      setDocuments(response.content || [])
      setError('')
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Failed to load history'))
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    loadHistory()
  }, [loadHistory])

  const handleDownload = async (doc: DocumentResponse) => {
    try {
      await documentApi.downloadDocument(doc.documentId)
      toast.info('Download started', `Opening download URL for ${doc.fileName}.`)
    } catch (err) {
      toast.error('Download failed', extractApiErrorMessage(err, 'Failed to generate download URL'))
    }
  }

  const handleRetry = async (doc: DocumentResponse) => {
    try {
      await documentApi.retryDocument(doc.documentId)
      toast.success('Retry queued', `${doc.fileName} reset to Pending.`)
      await loadHistory()
    } catch (err) {
      toast.error('Retry failed', extractApiErrorMessage(err, 'Failed to retry document'))
    }
  }

  const filteredDocuments = documents.filter((doc) => {
    const matchesSearch =
      doc.fileName.toLowerCase().includes(searchTerm.toLowerCase()) ||
      doc.documentId.toLowerCase().includes(searchTerm.toLowerCase())
    const matchesStatus = statusFilter === 'ALL' || doc.status === statusFilter
    return matchesSearch && matchesStatus
  })

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl sm:text-3xl font-bold tracking-tight text-[#0F172A] dark:text-white">
          Processing History
        </h1>
        <p className="text-sm text-[#64748B] dark:text-slate-400 mt-1">
          Lifecycle status, timestamps, and processing outcomes for your documents
        </p>
      </div>

      {error && (
        <div
          role="alert"
          className="p-4 bg-[#FEE2E2] dark:bg-red-950/40 border border-[#FECACA] dark:border-red-900 rounded-xl text-sm text-[#B91C1C] dark:text-red-300"
        >
          {error}
        </div>
      )}

      <div className="bg-white dark:bg-slate-900 p-5 sm:p-6 rounded-xl shadow-xs border border-[#E2E8F0] dark:border-slate-800 space-y-5">
        <div className="flex flex-col sm:flex-row gap-3">
          <div className="relative flex-1">
            <i className="bi bi-search absolute left-3.5 top-1/2 -translate-y-1/2 text-[#64748B] text-sm" />
            <input
              type="text"
              placeholder="Search history by file name or ID..."
              value={searchTerm}
              onChange={(e) => setSearchTerm(e.target.value)}
              className="w-full pl-9 pr-4 py-2 text-sm border border-[#E2E8F0] dark:border-slate-700 rounded-lg bg-white dark:bg-slate-800 text-[#0F172A] dark:text-slate-100 placeholder-[#64748B]/70 focus:outline-none focus:ring-2 focus:ring-[#2563EB]"
            />
          </div>
          <select
            aria-label="Filter history by status"
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
            className="sm:w-48 px-3 py-2 text-sm border border-[#E2E8F0] dark:border-slate-700 rounded-lg bg-white dark:bg-slate-800 text-[#0F172A] dark:text-slate-100 focus:outline-none focus:ring-2 focus:ring-[#2563EB]"
          >
            <option value="ALL">All Statuses</option>
            <option value="PENDING">Pending</option>
            <option value="PROCESSING">Processing</option>
            <option value="COMPLETED">Completed</option>
            <option value="FAILED">Failed</option>
          </select>
        </div>

        {loading ? (
          <TableSkeleton rows={5} />
        ) : filteredDocuments.length === 0 ? (
          <div className="text-center py-12">
            <i className="bi bi-clock-history text-3xl text-slate-300 dark:text-slate-600 block mb-2" />
            <p className="text-[#64748B] dark:text-slate-400 text-sm">
              No processing history records found
            </p>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse min-w-[820px]">
              <thead>
                <tr className="border-b border-[#E2E8F0] dark:border-slate-800">
                  <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                    Document
                  </th>
                  <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                    Activity &amp; Lifecycle
                  </th>
                  <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                    Previous → Current
                  </th>
                  <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                    Timestamp
                  </th>
                  <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                    Result
                  </th>
                  <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400 text-right">
                    Actions
                  </th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                {filteredDocuments.map((doc) => {
                  const summary = getActivitySummary(doc)
                  return (
                    <tr
                      key={doc.id}
                      className="hover:bg-[#F8FAFC] dark:hover:bg-slate-800/50 transition-colors"
                    >
                      <td className="py-3.5 pr-3">
                        <p className="text-sm font-medium text-[#0F172A] dark:text-slate-100 truncate max-w-[180px]">
                          {doc.fileName}
                        </p>
                        <div className="flex flex-wrap items-center gap-2 mt-1">
                          <span className="text-[11px] text-[#64748B] dark:text-slate-400">
                            Retries: {doc.retryCount}
                          </span>
                          <ClassificationBadge
                            requestedType={doc.requestedDocumentType}
                            detectedType={doc.detectedDocumentType}
                            confidence={doc.classificationConfidence}
                            requiresManualReview={doc.requiresManualReview}
                            reason={doc.classificationReason}
                            status={doc.status}
                            compact
                          />
                        </div>
                      </td>
                      <td className="py-3.5 pr-3 space-y-1.5">
                        <p className="text-xs font-semibold text-[#0F172A] dark:text-slate-200">
                          {summary.activity}
                        </p>
                        <LifecycleSteps status={doc.status} />
                      </td>
                      <td className="py-3.5 pr-3">
                        <div className="flex items-center gap-1.5 text-xs">
                          <span className="text-[#64748B] dark:text-slate-400">
                            {summary.previous}
                          </span>
                          <i className="bi bi-arrow-right text-[10px] text-[#64748B]" />
                          <StatusBadge status={doc.status} />
                        </div>
                      </td>
                      <td className="py-3.5 pr-3 text-xs text-[#64748B] dark:text-slate-400 whitespace-nowrap">
                        {formatTimestamp(doc.processedAt || doc.uploadedAt)}
                      </td>
                      <td className="py-3.5 pr-3 text-xs text-[#64748B] dark:text-slate-400 max-w-[180px] truncate">
                        {summary.result}
                      </td>
                      <td className="py-3.5 text-right">
                        <div className="inline-flex items-center gap-3">
                          {doc.status === 'COMPLETED' && (
                            <button
                              type="button"
                              className="text-[#15803D] hover:text-emerald-800 dark:text-emerald-400 text-xs font-semibold"
                              onClick={() => handleDownload(doc)}
                            >
                              Download
                            </button>
                          )}
                          {doc.status === 'FAILED' && (
                            <button
                              type="button"
                              className="text-[#B45309] hover:text-amber-800 dark:text-amber-400 text-xs font-semibold"
                              onClick={() => handleRetry(doc)}
                            >
                              Retry
                            </button>
                          )}
                          <button
                            type="button"
                            className="text-[#2563EB] hover:text-[#1D4ED8] dark:text-blue-400 text-xs font-semibold"
                            onClick={() => navigate(`/documents/${doc.documentId}`)}
                          >
                            Details
                          </button>
                        </div>
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  )
}
