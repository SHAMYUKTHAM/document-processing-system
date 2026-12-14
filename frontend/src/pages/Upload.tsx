import { useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { documentApi } from '../api'
import type { DocumentResponse } from '../api'
import { useToast } from '../hooks/useToast'
import { StatusBadge } from '../components/ui/StatusBadge'
import { extractApiErrorMessage, formatFileSize, formatFileTypeLabel } from '../utils/format'

interface QueuedFile {
  id: string
  file: File
  state: 'ready' | 'uploading' | 'uploaded' | 'failed'
  error?: string
  documentId?: string
}

const VALID_TYPES = ['application/pdf', 'image/png', 'image/jpg', 'image/jpeg']
const MAX_FILE_SIZE = 50 * 1024 * 1024 // 50MB

export const Upload = () => {
  const navigate = useNavigate()
  const toast = useToast()
  const fileInputRef = useRef<HTMLInputElement>(null)

  const [queue, setQueue] = useState<QueuedFile[]>([])
  const [uploadedDocs, setUploadedDocs] = useState<DocumentResponse[]>([])
  const [isDragging, setIsDragging] = useState(false)
  const [isUploading, setIsUploading] = useState(false)
  const [overallProgress, setOverallProgress] = useState(0)

  const addFiles = (incoming: File[]) => {
    const accepted: QueuedFile[] = []
    for (const file of incoming) {
      const trimmedName = file.name.trim()
      if (
        !trimmedName ||
        trimmedName.length > 255 ||
        trimmedName.startsWith('.') ||
        trimmedName.includes('..') ||
        trimmedName.includes('/') ||
        trimmedName.includes('\\')
      ) {
        toast.error('Invalid file name', `${file.name} contains invalid or unsupported characters.`)
        continue
      }
      if (!VALID_TYPES.includes(file.type)) {
        toast.error('File format is not supported', `${file.name} must be PDF, PNG, or JPG.`)
        continue
      }
      if (file.size <= 0 || file.size > MAX_FILE_SIZE) {
        toast.error('Invalid file size', `${file.name} must be between 1B and 50MB.`)
        continue
      }
      accepted.push({
        id: `${file.name}-${file.size}-${Date.now()}-${Math.random()}`,
        file,
        state: 'ready',
      })
    }
    if (accepted.length > 0) {
      setQueue((prev) => [...prev, ...accepted])
    }
  }

  const handleDrop = (e: React.DragEvent<HTMLDivElement>) => {
    e.preventDefault()
    setIsDragging(false)
    addFiles(Array.from(e.dataTransfer.files))
  }

  const handleDragOver = (e: React.DragEvent<HTMLDivElement>) => {
    e.preventDefault()
    if (!isDragging) setIsDragging(true)
  }

  const handleDragLeave = () => {
    setIsDragging(false)
  }

  const handleFileSelect = (e: React.ChangeEvent<HTMLInputElement>) => {
    if (e.target.files) {
      addFiles(Array.from(e.target.files))
      e.target.value = ''
    }
  }

  const removeQueuedFile = (id: string) => {
    setQueue((prev) => prev.filter((item) => item.id !== id))
  }

  const uploadSingleItem = async (item: QueuedFile): Promise<boolean> => {
    setQueue((prev) =>
      prev.map((q) => (q.id === item.id ? { ...q, state: 'uploading', error: undefined } : q))
    )

    try {
      const uploadResponse = await documentApi.generateUploadUrl(
        item.file.name,
        item.file.type,
        item.file.size
      )

      const putRes = await fetch(uploadResponse.uploadUrl, {
        method: 'PUT',
        body: item.file,
        headers: { 'Content-Type': item.file.type },
      })

      if (!putRes.ok) {
        throw new Error(`Storage upload failed (HTTP ${putRes.status})`)
      }

      await documentApi.confirmUpload(uploadResponse.documentId)

      let createdDoc: DocumentResponse | null = null
      try {
        createdDoc = await documentApi.getDocument(uploadResponse.documentId)
      } catch {
        createdDoc = {
          id: Date.now(),
          documentId: uploadResponse.documentId,
          fileName: item.file.name,
          fileType: item.file.type,
          fileSize: item.file.size,
          status: 'PENDING',
          retryCount: 0,
          uploadedAt: new Date().toISOString(),
        }
      }

      setQueue((prev) =>
        prev.map((q) =>
          q.id === item.id
            ? { ...q, state: 'uploaded', documentId: uploadResponse.documentId }
            : q
        )
      )
      setUploadedDocs((prev) => [createdDoc!, ...prev])
      return true
    } catch (err) {
      const msg = extractApiErrorMessage(err, 'Upload failed')
      setQueue((prev) =>
        prev.map((q) => (q.id === item.id ? { ...q, state: 'failed', error: msg } : q))
      )
      return false
    }
  }

  const handleUploadAll = async () => {
    if (isUploading) return
    const pendingItems = queue.filter((q) => q.state === 'ready' || q.state === 'failed')
    if (pendingItems.length === 0) return

    setIsUploading(true)
    setOverallProgress(0)
    let successCount = 0

    for (let i = 0; i < pendingItems.length; i++) {
      const ok = await uploadSingleItem(pendingItems[i])
      if (ok) successCount++
      setOverallProgress(Math.round(((i + 1) / pendingItems.length) * 100))
    }

    setIsUploading(false)

    if (successCount === pendingItems.length) {
      toast.success(
        'Document uploaded successfully',
        `${successCount} file${successCount > 1 ? 's' : ''} queued for processing (Pending).`
      )
    } else if (successCount > 0) {
      toast.warning(
        'Partial upload completed',
        `${successCount} of ${pendingItems.length} files uploaded. Retry failed files below.`
      )
    } else {
      toast.error('Upload failed', 'Check AWS S3 configuration and backend connectivity.')
    }
  }

  const handleRetryItem = async (item: QueuedFile) => {
    if (isUploading) return
    setIsUploading(true)
    const ok = await uploadSingleItem(item)
    setIsUploading(false)
    if (ok) {
      toast.success('Document uploaded successfully', `${item.file.name} is now Pending processing.`)
    } else {
      toast.error('Retry failed', `Could not upload ${item.file.name}.`)
    }
  }

  const refreshUploadedStatus = async (documentId: string) => {
    try {
      const latest = await documentApi.getDocumentStatus(documentId)
      setUploadedDocs((prev) =>
        prev.map((d) => (d.documentId === documentId ? latest : d))
      )
      toast.info('Status updated', `${latest.fileName}: ${latest.status}`)
    } catch (err) {
      toast.error('Status check failed', extractApiErrorMessage(err, 'Unable to refresh status'))
    }
  }

  const readyOrFailedCount = queue.filter(
    (q) => q.state === 'ready' || q.state === 'failed'
  ).length

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl sm:text-3xl font-bold tracking-tight text-[#0F172A] dark:text-white">
          Upload Documents
        </h1>
        <p className="text-sm text-[#64748B] dark:text-slate-400 mt-1">
          Upload PDF, PNG, or JPG files (up to 50 MB each) for cloud storage and text extraction
        </p>
      </div>

      {/* Dropzone Card */}
      <div className="bg-white dark:bg-slate-900 p-6 rounded-xl shadow-xs border border-[#E2E8F0] dark:border-slate-800 space-y-6">
        <div
          className={`upload-area border-2 border-dashed rounded-xl p-8 sm:p-10 cursor-pointer transition-all duration-200 ${
            isDragging
              ? 'border-[#2563EB] bg-[#EFF6FF] dark:bg-blue-950/40'
              : 'border-[#CBD5E1] dark:border-slate-700 bg-[#F8FAFC] dark:bg-slate-800/40 hover:border-[#2563EB] hover:bg-[#EFF6FF]/60 dark:hover:bg-blue-950/20'
          }`}
          onDrop={handleDrop}
          onDragOver={handleDragOver}
          onDragLeave={handleDragLeave}
          onClick={() => fileInputRef.current?.click()}
        >
          <div className="mx-auto mb-3 w-12 h-12 rounded-full bg-[#EFF6FF] dark:bg-blue-950/70 text-[#2563EB] dark:text-blue-400 flex items-center justify-center">
            <i className="bi bi-cloud-arrow-up text-2xl" />
          </div>
          <p className="text-[#0F172A] dark:text-slate-100 font-semibold text-base">
            Drag &amp; drop documents here
          </p>
          <p className="text-xs text-[#64748B] dark:text-slate-400 mt-1 mb-4">
            Supported formats: PDF, PNG, JPG · Maximum 50 MB per file
          </p>
          <button
            type="button"
            onClick={(e) => {
              e.stopPropagation()
              fileInputRef.current?.click()
            }}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium border border-[#E2E8F0] dark:border-slate-700 bg-white dark:bg-slate-800 text-[#0F172A] dark:text-slate-100 hover:bg-slate-50 dark:hover:bg-slate-700 transition-colors"
          >
            <i className="bi bi-folder2-open text-[#2563EB]" />
            <span>Browse Files</span>
          </button>
          <input
            ref={fileInputRef}
            id="file-input"
            type="file"
            multiple
            accept=".pdf,.png,.jpg,.jpeg"
            className="hidden"
            onChange={handleFileSelect}
          />
        </div>

        {/* Selected Queue */}
        {queue.length > 0 && (
          <div className="space-y-3">
            <div className="flex items-center justify-between">
              <h2 className="text-xs font-semibold uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                Upload Queue ({queue.length})
              </h2>
              {!isUploading && (
                <button
                  type="button"
                  onClick={() => setQueue([])}
                  className="text-xs font-medium text-[#64748B] hover:text-[#0F172A] dark:hover:text-slate-200"
                >
                  Clear list
                </button>
              )}
            </div>

            <div className="space-y-2.5">
              {queue.map((item) => (
                <div
                  key={item.id}
                  className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 p-3.5 rounded-xl border border-[#E2E8F0] dark:border-slate-800 bg-[#F8FAFC] dark:bg-slate-800/50"
                >
                  <div className="flex items-center gap-3 min-w-0">
                    <span className="w-9 h-9 rounded-lg bg-[#EFF6FF] dark:bg-blue-950/60 text-[#2563EB] dark:text-blue-400 flex items-center justify-center flex-shrink-0">
                      <i className="bi bi-file-earmark-text" />
                    </span>
                    <div className="min-w-0">
                      <p className="text-sm font-medium text-[#0F172A] dark:text-slate-100 truncate">
                        {item.file.name}
                      </p>
                      <p className="text-xs text-[#64748B] dark:text-slate-400">
                        {formatFileTypeLabel(item.file.type)} · {formatFileSize(item.file.size)}
                      </p>
                      {item.error && (
                        <p className="text-xs text-[#B91C1C] dark:text-red-400 mt-0.5">
                          {item.error}
                        </p>
                      )}
                    </div>
                  </div>

                  <div className="flex items-center gap-2.5 flex-shrink-0">
                    {item.state === 'ready' && (
                      <span className="px-2.5 py-0.5 rounded-full text-xs font-medium bg-[#F1F5F9] text-[#475569] border border-[#E2E8F0]">
                        Ready
                      </span>
                    )}
                    {item.state === 'uploading' && (
                      <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-xs font-medium bg-[#DBEAFE] text-[#1D4ED8] border border-[#BFDBFE]">
                        <span className="w-3 h-3 border-2 border-[#1D4ED8] border-t-transparent rounded-full animate-spin" />
                        Uploading
                      </span>
                    )}
                    {item.state === 'uploaded' && (
                      <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-xs font-medium bg-[#DCFCE7] text-[#15803D] border border-[#BBF7D0]">
                        <i className="bi bi-check-circle-fill" />
                        Uploaded (Pending)
                      </span>
                    )}
                    {item.state === 'failed' && (
                      <>
                        <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-xs font-medium bg-[#FEE2E2] text-[#B91C1C] border border-[#FECACA]">
                          <i className="bi bi-x-circle-fill" />
                          Failed
                        </span>
                        <button
                          type="button"
                          disabled={isUploading}
                          onClick={() => handleRetryItem(item)}
                          className="px-2.5 py-1 rounded-lg text-xs font-semibold bg-[#FEF3C7] text-[#B45309] border border-[#FDE68A] hover:bg-amber-200/70"
                        >
                          Retry
                        </button>
                      </>
                    )}
                    {(item.state === 'ready' || item.state === 'failed') && !isUploading && (
                      <button
                        type="button"
                        onClick={() => removeQueuedFile(item.id)}
                        aria-label={`Remove ${item.file.name}`}
                        className="text-[#64748B] hover:text-[#B91C1C] p-1 transition-colors"
                      >
                        <i className="bi bi-trash" />
                      </button>
                    )}
                  </div>
                </div>
              ))}
            </div>
          </div>
        )}

        {isUploading && (
          <div>
            <div className="flex justify-between text-xs mb-1.5">
              <span className="text-[#64748B] dark:text-slate-400">Uploading documents...</span>
              <span className="text-[#2563EB] dark:text-blue-400 font-semibold">
                {overallProgress}%
              </span>
            </div>
            <div className="w-full bg-slate-200 dark:bg-slate-800 rounded-full h-2 overflow-hidden">
              <div
                className="bg-[#2563EB] h-2 rounded-full transition-all duration-300"
                style={{ width: `${overallProgress}%` }}
              />
            </div>
          </div>
        )}

        <div className="flex flex-wrap items-center gap-3">
          <button
            type="button"
            onClick={handleUploadAll}
            disabled={readyOrFailedCount === 0 || isUploading}
            className="inline-flex items-center gap-2 px-5 py-2.5 rounded-lg text-sm font-semibold text-white bg-[#2563EB] hover:bg-[#1D4ED8] disabled:bg-slate-300 dark:disabled:bg-slate-700 disabled:cursor-not-allowed transition-colors"
          >
            {isUploading && (
              <span className="w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
            )}
            <span>
              {isUploading
                ? 'Uploading...'
                : `Upload ${readyOrFailedCount > 0 ? `(${readyOrFailedCount})` : 'Documents'}`}
            </span>
          </button>
        </div>
      </div>

      {/* Recently Uploaded Documents (Session) */}
      {uploadedDocs.length > 0 && (
        <div className="bg-white dark:bg-slate-900 p-6 rounded-xl shadow-xs border border-[#E2E8F0] dark:border-slate-800">
          <div className="flex items-center justify-between mb-4">
            <div>
              <h2 className="text-base font-semibold text-[#0F172A] dark:text-white">
                Uploaded Documents
              </h2>
              <p className="text-xs text-[#64748B] dark:text-slate-400">
                Processing begins in Pending status and updates automatically as workers complete
              </p>
            </div>
            <button
              type="button"
              onClick={() => navigate('/documents')}
              className="text-xs font-semibold text-[#2563EB] hover:text-[#1D4ED8]"
            >
              Manage all →
            </button>
          </div>
          <div className="divide-y divide-slate-100 dark:divide-slate-800">
            {uploadedDocs.map((doc) => (
              <div
                key={doc.documentId}
                className="py-3 flex flex-col sm:flex-row sm:items-center justify-between gap-3"
              >
                <div className="min-w-0">
                  <p className="text-sm font-medium text-[#0F172A] dark:text-white truncate">
                    {doc.fileName}
                  </p>
                  <p className="text-xs font-mono text-[#64748B] dark:text-slate-400">
                    {doc.documentId}
                  </p>
                </div>
                <div className="flex items-center gap-3 flex-shrink-0">
                  <StatusBadge status={doc.status} />
                  <button
                    type="button"
                    onClick={() => refreshUploadedStatus(doc.documentId)}
                    className="text-xs font-medium text-[#64748B] hover:text-[#0F172A] dark:text-slate-400 dark:hover:text-white"
                  >
                    Refresh
                  </button>
                  <button
                    type="button"
                    onClick={() => navigate(`/documents/${doc.documentId}`)}
                    className="text-xs font-semibold text-[#2563EB] hover:text-[#1D4ED8]"
                  >
                    View
                  </button>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  )
}
