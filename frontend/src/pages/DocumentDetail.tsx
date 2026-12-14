import { useState, useEffect, useCallback } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { documentApi } from '../api'
import type { DocumentResponse } from '../api'
import type {
  DocumentResultResponse,
  InvoiceExtractedData,
  MarksheetExtractedData,
  ResumeExtractedData,
} from '../types'
import { useToast } from '../hooks/useToast'
import { StatusBadge } from '../components/ui/StatusBadge'
import {
  ClassificationBadge,
  formatConfidencePercent,
  formatDocumentTypeLabel,
} from '../components/ui/ClassificationBadge'
import { ExtractionStatusBadge } from '../components/extraction/ExtractionStatusBadge'
import { InvoiceExtractionView } from '../components/extraction/InvoiceExtractionView'
import { ResumeExtractionView } from '../components/extraction/ResumeExtractionView'
import { MarksheetExtractionView } from '../components/extraction/MarksheetExtractionView'
import { TableSkeleton } from '../components/ui/Skeleton'
import {
  extractApiErrorMessage,
  formatFileSize,
  formatFileTypeLabel,
  formatTimestamp,
} from '../utils/format'

export const DocumentDetail = () => {
  const { documentId } = useParams<{ documentId: string }>()
  const navigate = useNavigate()
  const toast = useToast()
  const [doc, setDoc] = useState<DocumentResponse | null>(null)
  const [result, setResult] = useState<DocumentResultResponse | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const loadDetail = useCallback(async () => {
    if (!documentId) return
    setLoading(true)
    try {
      const docData = await documentApi.getDocument(documentId)
      setDoc(docData)
      setError('')
      if (docData.status === 'COMPLETED') {
        try {
          const resData = await documentApi.getDocumentResult(documentId)
          setResult(resData)
        } catch {
          setResult(null)
        }
      }
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Failed to load document details'))
    } finally {
      setLoading(false)
    }
  }, [documentId])

  useEffect(() => {
    loadDetail()
  }, [loadDetail])

  const handleDownload = async () => {
    if (!doc) return
    try {
      await documentApi.downloadDocument(doc.documentId)
      toast.info('Download started', `Opening download URL for ${doc.fileName}.`)
    } catch (err) {
      toast.error('Download failed', extractApiErrorMessage(err, 'Unable to generate download URL'))
    }
  }

  const handleRetry = async () => {
    if (!doc) return
    try {
      await documentApi.retryDocument(doc.documentId)
      toast.success('Retry queued', `${doc.fileName} reset to Pending.`)
      await loadDetail()
    } catch (err) {
      toast.error('Retry failed', extractApiErrorMessage(err, 'Unable to retry document'))
    }
  }

  if (loading) {
    return (
      <div className="max-w-4xl bg-white dark:bg-slate-900 p-6 rounded-xl border border-[#E2E8F0] dark:border-slate-800">
        <TableSkeleton rows={4} />
      </div>
    )
  }

  return (
    <div className="max-w-4xl space-y-4">
      <button
        type="button"
        onClick={() => navigate('/documents')}
        className="inline-flex items-center gap-1.5 text-sm text-[#2563EB] hover:text-[#1D4ED8] dark:text-blue-400 font-medium"
      >
        <i className="bi bi-arrow-left" />
        <span>Back to Documents</span>
      </button>

      {error && (
        <div
          role="alert"
          className="p-4 bg-[#FEE2E2] dark:bg-red-950/40 border border-[#FECACA] dark:border-red-900 rounded-xl text-sm text-[#B91C1C] dark:text-red-300"
        >
          {error}
        </div>
      )}

      {doc && (
        <div className="bg-white dark:bg-slate-900 p-6 rounded-xl shadow-xs border border-[#E2E8F0] dark:border-slate-800 space-y-6">
          <div className="flex flex-col sm:flex-row sm:justify-between sm:items-start gap-4">
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2.5">
                <h1 className="text-2xl font-bold text-[#0F172A] dark:text-white truncate">
                  {doc.fileName}
                </h1>
                <StatusBadge status={doc.status} />
                <ClassificationBadge
                  requestedType={result?.requestedDocumentType || doc.requestedDocumentType}
                  detectedType={result?.detectedDocumentType ?? doc.detectedDocumentType}
                  confidence={result?.classificationConfidence ?? doc.classificationConfidence}
                  requiresManualReview={result?.requiresManualReview ?? doc.requiresManualReview}
                  reason={result?.classificationReason ?? doc.classificationReason}
                  status={doc.status}
                  compact
                />
              </div>
              <p className="text-xs font-mono text-[#64748B] dark:text-slate-400 mt-1">
                ID: {doc.documentId}
              </p>
            </div>

            <div className="flex items-center gap-2.5 flex-shrink-0">
              {doc.status === 'FAILED' && (
                <button
                  type="button"
                  onClick={handleRetry}
                  className="inline-flex items-center gap-1.5 px-4 py-2 text-sm font-medium bg-[#FEF3C7] text-[#B45309] border border-[#FDE68A] rounded-lg hover:bg-amber-200/70 transition-colors"
                >
                  <i className="bi bi-arrow-clockwise" />
                  <span>Retry</span>
                </button>
              )}
              <button
                type="button"
                onClick={handleDownload}
                className="inline-flex items-center gap-2 px-4 py-2 text-sm font-semibold text-white bg-[#2563EB] rounded-lg hover:bg-[#1D4ED8] transition-colors"
              >
                <i className="bi bi-download" />
                <span>Download</span>
              </button>
            </div>
          </div>

          <div className="grid grid-cols-2 md:grid-cols-5 gap-4 p-4 rounded-xl bg-[#F8FAFC] dark:bg-slate-800/60 border border-[#E2E8F0] dark:border-slate-700 text-sm">
            <div>
              <span className="text-xs text-[#64748B] dark:text-slate-400 block">Format</span>
              <span className="font-semibold text-[#0F172A] dark:text-white">
                {formatFileTypeLabel(doc.fileType)}
              </span>
            </div>
            <div>
              <span className="text-xs text-[#64748B] dark:text-slate-400 block">Size</span>
              <span className="font-semibold text-[#0F172A] dark:text-white">
                {formatFileSize(doc.fileSize)}
              </span>
            </div>
            <div>
              <span className="text-xs text-[#64748B] dark:text-slate-400 block">Uploaded</span>
              <span className="font-semibold text-[#0F172A] dark:text-white text-xs">
                {formatTimestamp(doc.uploadedAt)}
              </span>
            </div>
            <div>
              <span className="text-xs text-[#64748B] dark:text-slate-400 block">Processed</span>
              <span className="font-semibold text-[#0F172A] dark:text-white text-xs">
                {formatTimestamp(doc.processedAt)}
              </span>
            </div>
            <div>
              <span className="text-xs text-[#64748B] dark:text-slate-400 block">Retries</span>
              <span className="font-semibold text-[#0F172A] dark:text-white">{doc.retryCount}</span>
            </div>
          </div>

          {doc.errorMessage && (
            <div className="p-3.5 bg-[#FEE2E2] dark:bg-red-950/40 border border-[#FECACA] dark:border-red-900 rounded-lg text-sm text-[#B91C1C] dark:text-red-300">
              Error: {doc.errorMessage}
            </div>
          )}

          {/* Classification Details */}
          <div className="p-4 rounded-xl bg-[#F8FAFC] dark:bg-slate-800/40 border border-[#E2E8F0] dark:border-slate-700 space-y-3">
            <div className="flex items-center justify-between gap-2">
              <h2 className="text-sm font-semibold text-[#0F172A] dark:text-white">
                Document Classification
              </h2>
              {(result?.requiresManualReview ?? doc.requiresManualReview) && (
                <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-xs font-medium bg-[#FEF3C7] text-[#B45309] border border-[#FDE68A] dark:bg-amber-950/60 dark:text-amber-300 dark:border-amber-900">
                  <i className="bi bi-exclamation-triangle-fill" />
                  <span>Manual Review Recommended</span>
                </span>
              )}
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 text-sm">
              <div>
                <span className="text-xs text-[#64748B] dark:text-slate-400 block">
                  Requested Type
                </span>
                <span className="font-semibold text-[#0F172A] dark:text-white">
                  {formatDocumentTypeLabel(result?.requestedDocumentType || doc.requestedDocumentType || 'AUTO')}
                </span>
              </div>
              <div>
                <span className="text-xs text-[#64748B] dark:text-slate-400 block">
                  Detected Type
                </span>
                <span className="font-semibold text-[#0F172A] dark:text-white">
                  {formatDocumentTypeLabel(result?.detectedDocumentType ?? doc.detectedDocumentType)}
                </span>
              </div>
              <div>
                <span className="text-xs text-[#64748B] dark:text-slate-400 block">
                  Classification Confidence
                </span>
                <span className="font-semibold text-[#0F172A] dark:text-white">
                  {formatConfidencePercent(result?.classificationConfidence ?? doc.classificationConfidence) || '—'}
                </span>
              </div>
            </div>

            {(result?.classificationReason ?? doc.classificationReason) && (
              <p
                className={`text-xs px-3 py-2 rounded-lg border ${
                  (result?.requiresManualReview ?? doc.requiresManualReview)
                    ? 'bg-[#FEF3C7] border-[#FDE68A] text-[#B45309] dark:bg-amber-950/40 dark:border-amber-900 dark:text-amber-300'
                    : 'bg-white border-[#E2E8F0] text-[#64748B] dark:bg-slate-900 dark:border-slate-700 dark:text-slate-300'
                }`}
              >
                {result?.classificationReason ?? doc.classificationReason}
              </p>
            )}
          </div>

          {/* Structured Extraction Panel */}
          {doc.status === 'COMPLETED' && (() => {
            let parsedMeta: Record<string, unknown> | null = null
            if (result?.extractionMetadata) {
              try {
                const candidate = JSON.parse(result.extractionMetadata)
                if (candidate && typeof candidate === 'object') {
                  parsedMeta = candidate as Record<string, unknown>
                }
              } catch {
                parsedMeta = null
              }
            }

            const structuredData =
              result?.extractedData && Object.keys(result.extractedData).length > 0
                ? result.extractedData
                : parsedMeta?.extractedData && typeof parsedMeta.extractedData === 'object'
                  ? (parsedMeta.extractedData as Record<string, unknown>)
                  : null

            const effectiveType = result?.detectedDocumentType ?? doc.detectedDocumentType ?? result?.documentType
            const missingFields = Array.isArray(result?.missingFields)
              ? result.missingFields
              : Array.isArray(parsedMeta?.missingFields)
                ? (parsedMeta.missingFields as string[])
                : []
            const validationWarnings = Array.isArray(result?.validationWarnings)
              ? result.validationWarnings
              : Array.isArray(parsedMeta?.validationWarnings)
                ? (parsedMeta.validationWarnings as string[])
                : []
            const extractionStatus =
              result?.extractionStatus ??
              (typeof parsedMeta?.extractionStatus === 'string' ? parsedMeta.extractionStatus : null)

            return (
              <div className="p-4 rounded-xl bg-[#F8FAFC] dark:bg-slate-800/40 border border-[#E2E8F0] dark:border-slate-700 space-y-4">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <h2 className="text-sm font-semibold text-[#0F172A] dark:text-white">
                      Structured Extraction
                    </h2>
                    {result?.schemaVersion && (
                      <span className="text-[11px] font-mono text-[#64748B] dark:text-slate-400">
                        v{result.schemaVersion}
                      </span>
                    )}
                  </div>
                  <ExtractionStatusBadge status={extractionStatus} />
                </div>

                {validationWarnings.length > 0 && (
                  <div className="p-3 rounded-lg bg-[#FEF3C7] dark:bg-amber-950/40 border border-[#FDE68A] dark:border-amber-900 space-y-1">
                    <p className="text-xs font-semibold text-[#B45309] dark:text-amber-300 flex items-center gap-1.5">
                      <i className="bi bi-exclamation-triangle-fill" />
                      <span>Validation Warnings</span>
                    </p>
                    <ul className="list-disc list-inside text-xs text-[#B45309] dark:text-amber-200 space-y-0.5">
                      {validationWarnings.map((warn, idx) => (
                        <li key={idx}>{warn}</li>
                      ))}
                    </ul>
                  </div>
                )}

                {structuredData && Object.keys(structuredData).length > 0 ? (
                  <>
                    {effectiveType === 'INVOICE' && (
                      <InvoiceExtractionView data={structuredData as InvoiceExtractedData} />
                    )}
                    {effectiveType === 'RESUME' && (
                      <ResumeExtractionView data={structuredData as ResumeExtractedData} />
                    )}
                    {effectiveType === 'MARKSHEET' && (
                      <MarksheetExtractionView data={structuredData as MarksheetExtractedData} />
                    )}
                    {effectiveType !== 'INVOICE' &&
                      effectiveType !== 'RESUME' &&
                      effectiveType !== 'MARKSHEET' && (
                        <p className="text-xs text-[#64748B] dark:text-slate-400">
                          No structured schema is mapped for document category {String(effectiveType || 'OTHER')}.
                        </p>
                      )}
                  </>
                ) : (
                  <p className="text-xs text-[#64748B] dark:text-slate-400 py-2">
                    No structured extraction data available for this document. Review the raw OCR text below.
                  </p>
                )}

                {missingFields.length > 0 && (
                  <div>
                    <span className="text-xs font-medium text-[#64748B] dark:text-slate-400 block mb-1.5">
                      Missing Expected Fields
                    </span>
                    <div className="flex flex-wrap gap-1.5">
                      {missingFields.map((field) => (
                        <span
                          key={field}
                          className="px-2 py-0.5 rounded-md text-[11px] font-mono bg-white dark:bg-slate-900 border border-[#E2E8F0] dark:border-slate-700 text-[#64748B] dark:text-slate-300"
                        >
                          {field}
                        </span>
                      ))}
                    </div>
                  </div>
                )}
              </div>
            )
          })()}

          <div>
            <h2 className="text-base font-semibold text-[#0F172A] dark:text-white mb-2">
              Extracted Information (Raw OCR Text)
            </h2>
            <pre className="p-4 bg-[#F8FAFC] dark:bg-slate-950 border border-[#E2E8F0] dark:border-slate-800 rounded-xl text-sm text-[#0F172A] dark:text-slate-200 whitespace-pre-wrap min-h-[150px]">
              {result?.extractedText || 'No extracted information available yet.'}
            </pre>
          </div>
        </div>
      )}
    </div>
  )
}
