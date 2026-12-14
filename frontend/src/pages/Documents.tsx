import { useState, useEffect, useCallback } from 'react'
import { useNavigate } from 'react-router-dom'
import { documentApi } from '../api'
import type { DocumentResponse } from '../api'
import type { DocumentType } from '../types'
import { useToast } from '../hooks/useToast'
import { StatusBadge } from '../components/ui/StatusBadge'
import { ClassificationBadge } from '../components/ui/ClassificationBadge'
import { ConfirmModal } from '../components/ui/ConfirmModal'
import { TableSkeleton } from '../components/ui/Skeleton'
import {
  extractApiErrorMessage,
  formatFileSize,
  formatFileTypeLabel,
  formatTimestamp,
} from '../utils/format'

const PAGE_SIZE = 10

export const Documents = () => {
  const navigate = useNavigate()
  const toast = useToast()

  const [documents, setDocuments] = useState<DocumentResponse[]>([])
  const [totalElements, setTotalElements] = useState(0)
  const [page, setPage] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const [searchTerm, setSearchTerm] = useState('')
  const [statusFilter, setStatusFilter] = useState('ALL')
  const [typeFilter, setTypeFilter] = useState('ALL')
  const [docTypeFilter, setDocTypeFilter] = useState<'ALL' | DocumentType>('ALL')
  const [sortOrder, setSortOrder] = useState<'desc' | 'asc'>('desc')

  const [deleteTarget, setDeleteTarget] = useState<DocumentResponse | null>(null)
  const [isDeleting, setIsDeleting] = useState(false)

  const loadDocuments = useCallback(async () => {
    setLoading(true)
    try {
      const response = await documentApi.getUserDocuments(
        page,
        PAGE_SIZE,
        docTypeFilter === 'ALL' ? undefined : docTypeFilter
      )
      setDocuments(response.content || [])
      setTotalElements(response.totalElements ?? (response.content?.length || 0))
      setError('')
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Failed to load documents'))
    } finally {
      setLoading(false)
    }
  }, [page, docTypeFilter])

  useEffect(() => {
    loadDocuments()
  }, [loadDocuments])

  const filteredDocuments = documents
    .filter((doc) => {
      const matchesSearch =
        doc.fileName.toLowerCase().includes(searchTerm.toLowerCase()) ||
        doc.documentId.toLowerCase().includes(searchTerm.toLowerCase())
      const matchesStatus = statusFilter === 'ALL' || doc.status === statusFilter
      const typeLabel = formatFileTypeLabel(doc.fileType)
      const matchesType = typeFilter === 'ALL' || typeLabel === typeFilter
      return matchesSearch && matchesStatus && matchesType
    })
    .sort((a, b) => {
      const ta = new Date(a.uploadedAt).getTime() || 0
      const tb = new Date(b.uploadedAt).getTime() || 0
      return sortOrder === 'desc' ? tb - ta : ta - tb
    })

  const handleDownload = async (doc: DocumentResponse) => {
    try {
      await documentApi.downloadDocument(doc.documentId)
      toast.info('Download started', `Opening download URL for ${doc.fileName}.`)
    } catch (err) {
      toast.error('Download failed', extractApiErrorMessage(err, 'Unable to download document'))
    }
  }

  const handleRetry = async (doc: DocumentResponse) => {
    try {
      await documentApi.retryDocument(doc.documentId)
      toast.success('Retry queued', `${doc.fileName} is back in Pending status.`)
      await loadDocuments()
    } catch (err) {
      toast.error('Retry failed', extractApiErrorMessage(err, 'Unable to retry document'))
    }
  }

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return
    setIsDeleting(true)
    try {
      await documentApi.deleteDocument(deleteTarget.documentId)
      toast.success('Document deleted', `${deleteTarget.fileName} was removed.`)
      setDeleteTarget(null)
      await loadDocuments()
    } catch (err) {
      toast.error('Delete failed', extractApiErrorMessage(err, 'Failed to delete document'))
    } finally {
      setIsDeleting(false)
    }
  }

  const totalPages = Math.max(1, Math.ceil(totalElements / PAGE_SIZE))

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl sm:text-3xl font-bold tracking-tight text-[#0F172A] dark:text-white">
            Documents
          </h1>
          <p className="text-sm text-[#64748B] dark:text-slate-400 mt-1">
            Search, filter, inspect, download, and manage your uploaded documents
          </p>
        </div>
        <button
          type="button"
          onClick={() => navigate('/upload')}
          className="inline-flex items-center justify-center gap-2 px-4 py-2.5 rounded-lg text-sm font-semibold text-white bg-[#2563EB] hover:bg-[#1D4ED8] shadow-xs transition-colors"
        >
          <i className="bi bi-cloud-arrow-up" />
          <span>Upload Document</span>
        </button>
      </div>

      {error && (
        <div
          role="alert"
          className="p-4 bg-[#FEE2E2] dark:bg-red-950/40 border border-[#FECACA] dark:border-red-900 rounded-xl text-sm text-[#B91C1C] dark:text-red-300 flex items-center gap-2.5"
        >
          <i className="bi bi-exclamation-circle-fill flex-shrink-0" />
          <span>{error}</span>
        </div>
      )}

      <div className="bg-white dark:bg-slate-900 p-5 sm:p-6 rounded-xl shadow-xs border border-[#E2E8F0] dark:border-slate-800 space-y-5">
        {/* Search & Filter Controls */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-12 gap-3">
          <div className="relative lg:col-span-4">
            <i className="bi bi-search absolute left-3.5 top-1/2 -translate-y-1/2 text-[#64748B] text-sm" />
            <input
              type="text"
              placeholder="Search by file name or document ID..."
              value={searchTerm}
              onChange={(e) => setSearchTerm(e.target.value)}
              className="w-full pl-9 pr-4 py-2 text-sm border border-[#E2E8F0] dark:border-slate-700 rounded-lg bg-white dark:bg-slate-800 text-[#0F172A] dark:text-slate-100 placeholder-[#64748B]/70 focus:outline-none focus:ring-2 focus:ring-[#2563EB]"
            />
          </div>

          <div className="lg:col-span-2">
            <select
              aria-label="Filter by document category"
              value={docTypeFilter}
              onChange={(e) => {
                setPage(0)
                setDocTypeFilter(e.target.value as 'ALL' | DocumentType)
              }}
              className="w-full px-3 py-2 text-sm border border-[#E2E8F0] dark:border-slate-700 rounded-lg bg-white dark:bg-slate-800 text-[#0F172A] dark:text-slate-100 focus:outline-none focus:ring-2 focus:ring-[#2563EB]"
            >
              <option value="ALL">All Categories</option>
              <option value="AUTO">Auto</option>
              <option value="INVOICE">Invoice</option>
              <option value="RESUME">Resume</option>
              <option value="MARKSHEET">Marksheet</option>
              <option value="OTHER">Other</option>
            </select>
          </div>

          <div className="lg:col-span-2">
            <select
              aria-label="Filter by status"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
              className="w-full px-3 py-2 text-sm border border-[#E2E8F0] dark:border-slate-700 rounded-lg bg-white dark:bg-slate-800 text-[#0F172A] dark:text-slate-100 focus:outline-none focus:ring-2 focus:ring-[#2563EB]"
            >
              <option value="ALL">All Statuses</option>
              <option value="PENDING">Pending</option>
              <option value="PROCESSING">Processing</option>
              <option value="COMPLETED">Completed</option>
              <option value="FAILED">Failed</option>
            </select>
          </div>

          <div className="lg:col-span-2">
            <select
              aria-label="Filter by file type"
              value={typeFilter}
              onChange={(e) => setTypeFilter(e.target.value)}
              className="w-full px-3 py-2 text-sm border border-[#E2E8F0] dark:border-slate-700 rounded-lg bg-white dark:bg-slate-800 text-[#0F172A] dark:text-slate-100 focus:outline-none focus:ring-2 focus:ring-[#2563EB]"
            >
              <option value="ALL">All Formats</option>
              <option value="PDF">PDF</option>
              <option value="PNG">PNG</option>
              <option value="JPG">JPG</option>
            </select>
          </div>

          <div className="lg:col-span-2 flex items-center gap-2">
            <select
              aria-label="Sort by date"
              value={sortOrder}
              onChange={(e) => setSortOrder(e.target.value as 'desc' | 'asc')}
              className="flex-1 px-3 py-2 text-sm border border-[#E2E8F0] dark:border-slate-700 rounded-lg bg-white dark:bg-slate-800 text-[#0F172A] dark:text-slate-100 focus:outline-none focus:ring-2 focus:ring-[#2563EB]"
            >
              <option value="desc">Newest first</option>
              <option value="asc">Oldest first</option>
            </select>
            <button
              type="button"
              onClick={loadDocuments}
              title="Refresh documents"
              className="inline-flex items-center justify-center w-9 h-9 rounded-lg border border-[#E2E8F0] dark:border-slate-700 text-[#64748B] hover:text-[#0F172A] dark:hover:text-white hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors"
            >
              <i className="bi bi-arrow-clockwise" />
            </button>
          </div>
        </div>

        {loading ? (
          <TableSkeleton rows={6} />
        ) : filteredDocuments.length === 0 ? (
          <div className="text-center py-12">
            <i className="bi bi-inbox text-3xl text-slate-300 dark:text-slate-600 block mb-2" />
            <p className="text-[#0F172A] dark:text-slate-200 font-medium text-sm">
              No matching documents found
            </p>
            <p className="text-xs text-[#64748B] dark:text-slate-400 mt-1">
              Try adjusting your search query or filters, or upload a new document.
            </p>
          </div>
        ) : (
          <>
            {/* Desktop / Tablet Table */}
            <div className="hidden md:block overflow-x-auto">
              <table className="w-full text-left border-collapse min-w-[760px]">
                <thead>
                  <tr className="border-b border-[#E2E8F0] dark:border-slate-800">
                    <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                      Document Name
                    </th>
                    <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                      Format
                    </th>
                    <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                      Classification
                    </th>
                    <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                      Size
                    </th>
                    <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                      Upload Date
                    </th>
                    <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                      Status
                    </th>
                    <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                      Completed
                    </th>
                    <th className="pb-3 text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400 text-right">
                      Actions
                    </th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                  {filteredDocuments.map((doc) => (
                    <tr
                      key={doc.id}
                      className="hover:bg-[#F8FAFC] dark:hover:bg-slate-800/50 transition-colors"
                    >
                      <td className="py-3.5 pr-3">
                        <div className="flex items-center gap-2.5">
                          <i className="bi bi-file-earmark-text text-[#2563EB] dark:text-blue-400" />
                          <div className="min-w-0">
                            <p className="text-sm font-medium text-[#0F172A] dark:text-slate-100 truncate max-w-[200px]">
                              {doc.fileName}
                            </p>
                            <p className="text-[11px] font-mono text-[#64748B] dark:text-slate-400">
                              {doc.documentId}
                            </p>
                          </div>
                        </div>
                      </td>
                      <td className="py-3.5 pr-3 text-xs font-medium text-[#64748B] dark:text-slate-400">
                        {formatFileTypeLabel(doc.fileType)}
                      </td>
                      <td className="py-3.5 pr-3">
                        <ClassificationBadge
                          requestedType={doc.requestedDocumentType}
                          detectedType={doc.detectedDocumentType}
                          confidence={doc.classificationConfidence}
                          requiresManualReview={doc.requiresManualReview}
                          reason={doc.classificationReason}
                          status={doc.status}
                        />
                      </td>
                      <td className="py-3.5 pr-3 text-xs text-[#64748B] dark:text-slate-400">
                        {formatFileSize(doc.fileSize)}
                      </td>
                      <td className="py-3.5 pr-3 text-xs text-[#64748B] dark:text-slate-400 whitespace-nowrap">
                        {formatTimestamp(doc.uploadedAt)}
                      </td>
                      <td className="py-3.5 pr-3">
                        <StatusBadge status={doc.status} />
                      </td>
                      <td className="py-3.5 pr-3 text-xs text-[#64748B] dark:text-slate-400 whitespace-nowrap">
                        {formatTimestamp(doc.processedAt)}
                      </td>
                      <td className="py-3.5 text-right">
                        <div className="inline-flex items-center gap-2.5">
                          <button
                            type="button"
                            onClick={() => navigate(`/documents/${doc.documentId}`)}
                            className="text-[#2563EB] hover:text-[#1D4ED8] dark:text-blue-400 text-xs font-semibold"
                          >
                            View
                          </button>
                          <button
                            type="button"
                            onClick={() => handleDownload(doc)}
                            className="text-[#475569] hover:text-[#0F172A] dark:text-slate-300 text-xs font-medium"
                          >
                            Download
                          </button>
                          {doc.status === 'FAILED' && (
                            <button
                              type="button"
                              onClick={() => handleRetry(doc)}
                              className="text-[#B45309] hover:text-amber-800 dark:text-amber-400 text-xs font-semibold"
                            >
                              Retry
                            </button>
                          )}
                          <button
                            type="button"
                            onClick={() => setDeleteTarget(doc)}
                            className="text-[#B91C1C] hover:text-red-800 dark:text-red-400 text-xs font-semibold"
                          >
                            Delete
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            {/* Mobile Card Layout */}
            <div className="md:hidden space-y-3">
              {filteredDocuments.map((doc) => (
                <div
                  key={`mobile-${doc.id}`}
                  className="rounded-xl border border-[#E2E8F0] dark:border-slate-800 p-4 space-y-3 bg-[#F8FAFC]/60 dark:bg-slate-800/40"
                >
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <p className="text-sm font-semibold text-[#0F172A] dark:text-white truncate">
                        {doc.fileName}
                      </p>
                      <p className="text-[11px] font-mono text-[#64748B] dark:text-slate-400">
                        {doc.documentId}
                      </p>
                    </div>
                    <StatusBadge status={doc.status} />
                  </div>
                  <div className="flex flex-wrap items-center gap-x-4 gap-y-1.5 text-xs text-[#64748B] dark:text-slate-400">
                    <span>{formatFileTypeLabel(doc.fileType)}</span>
                    <span>{formatFileSize(doc.fileSize)}</span>
                    <span>{formatTimestamp(doc.uploadedAt)}</span>
                    <ClassificationBadge
                      requestedType={doc.requestedDocumentType}
                      detectedType={doc.detectedDocumentType}
                      confidence={doc.classificationConfidence}
                      requiresManualReview={doc.requiresManualReview}
                      reason={doc.classificationReason}
                      status={doc.status}
                    />
                  </div>
                  <div className="pt-2 border-t border-slate-200/80 dark:border-slate-700 flex flex-wrap gap-3 text-xs">
                    <button
                      type="button"
                      onClick={() => navigate(`/documents/${doc.documentId}`)}
                      className="font-semibold text-[#2563EB]"
                    >
                      View
                    </button>
                    <button
                      type="button"
                      onClick={() => handleDownload(doc)}
                      className="font-medium text-[#475569] dark:text-slate-300"
                    >
                      Download
                    </button>
                    {doc.status === 'FAILED' && (
                      <button
                        type="button"
                        onClick={() => handleRetry(doc)}
                        className="font-semibold text-[#B45309]"
                      >
                        Retry
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => setDeleteTarget(doc)}
                      className="font-semibold text-[#B91C1C] ml-auto"
                    >
                      Delete
                    </button>
                  </div>
                </div>
              ))}
            </div>
          </>
        )}

        {/* Pagination Bar */}
        <div className="pt-4 border-t border-[#E2E8F0] dark:border-slate-800 flex flex-col sm:flex-row items-center justify-between gap-3 text-xs text-[#64748B] dark:text-slate-400">
          <span>
            Page {page + 1} of {totalPages} · {totalElements} total document
            {totalElements === 1 ? '' : 's'}
          </span>
          <div className="flex items-center gap-2">
            <button
              type="button"
              disabled={page === 0 || loading}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
              className="px-3 py-1.5 rounded-lg border border-[#E2E8F0] dark:border-slate-700 bg-white dark:bg-slate-800 text-[#0F172A] dark:text-slate-200 disabled:opacity-40 hover:bg-slate-50 dark:hover:bg-slate-700 transition-colors"
            >
              Previous
            </button>
            <button
              type="button"
              disabled={page + 1 >= totalPages || loading}
              onClick={() => setPage((p) => p + 1)}
              className="px-3 py-1.5 rounded-lg border border-[#E2E8F0] dark:border-slate-700 bg-white dark:bg-slate-800 text-[#0F172A] dark:text-slate-200 disabled:opacity-40 hover:bg-slate-50 dark:hover:bg-slate-700 transition-colors"
            >
              Next
            </button>
          </div>
        </div>
      </div>

      <ConfirmModal
        open={Boolean(deleteTarget)}
        title="Delete Document"
        message={`Are you sure you want to delete "${deleteTarget?.fileName || ''}"? This removes the document record and any stored object.`}
        confirmLabel="Delete"
        variant="danger"
        loading={isDeleting}
        onConfirm={handleConfirmDelete}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  )
}
