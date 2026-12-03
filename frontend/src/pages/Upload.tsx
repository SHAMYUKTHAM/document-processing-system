import { useState } from 'react'
import { documentApi } from '../api'

export const Upload = () => {
  const [files, setFiles] = useState<File[]>([])
  const [uploadStatus, setUploadStatus] = useState<'idle' | 'uploading' | 'complete'>('idle')
  const [uploadProgress, setUploadProgress] = useState(0)
  const [error, setError] = useState('')
  const [successMessage, setSuccessMessage] = useState('')

  const handleDrop = (e: React.DragEvent<HTMLDivElement>) => {
    e.preventDefault()
    const droppedFiles = Array.from(e.dataTransfer.files)
    setFiles((prev) => [...prev, ...droppedFiles.filter((f) => isValidFile(f))])
    setUploadStatus('idle')
  }

  const handleDragOver = (e: React.DragEvent<HTMLDivElement>) => {
    e.preventDefault()
  }

  const handleFileSelect = (e: React.ChangeEvent<HTMLInputElement>) => {
    if (e.target.files) {
      const newFiles = Array.from(e.target.files)
      setFiles((prev) => [...prev, ...newFiles.filter((f) => isValidFile(f))])
      setUploadStatus('idle')
    }
  }

  const isValidFile = (file: File) => {
    const validTypes = ['application/pdf', 'image/png', 'image/jpg', 'image/jpeg']
    const maxSize = 50 * 1024 * 1024 // 50MB

    if (!validTypes.includes(file.type)) {
      setError(`${file.name} is not a valid file type. Supported: PDF, PNG, JPG`)
      return false
    }

    if (file.size > maxSize) {
      setError(`${file.name} exceeds 50MB limit`)
      return false
    }

    return true
  }

  const removeFile = (index: number) => {
    setFiles((prev) => prev.filter((_, i) => i !== index))
  }

  const handleUpload = async () => {
    if (files.length === 0) return

    setUploadStatus('uploading')
    setUploadProgress(0)
    setError('')
    setSuccessMessage('')

    try {
      for (let i = 0; i < files.length; i++) {
        const file = files[i]
        setUploadProgress(Math.round(((i + 1) / files.length) * 100))

        const uploadResponse = await documentApi.generateUploadUrl(
          file.name,
          file.type,
          file.size
        )

        const putRes = await fetch(uploadResponse.uploadUrl, {
          method: 'PUT',
          body: file,
          headers: { 'Content-Type': file.type },
        })

        if (!putRes.ok) {
          throw new Error(`S3 upload failed with status ${putRes.status}`)
        }

        await documentApi.confirmUpload(uploadResponse.documentId)
      }

      setUploadStatus('complete')
      setSuccessMessage('All documents uploaded successfully!')
      setFiles([])
    } catch (err: any) {
      setError(err?.response?.data?.error || err.message || 'Upload failed')
      setUploadStatus('idle')
    }
  }

  return (
    <div className="py-6">
      <div className="container mx-auto px-4">
        <div className="flex justify-between items-center mb-6">
          <div>
            <h1 className="text-3xl font-bold text-gray-800 mb-1">Upload Documents</h1>
            <p className="text-gray-600">Upload PDF, PNG, or JPG files for processing</p>
          </div>
        </div>

        <div className="bg-white p-6 rounded-lg shadow-sm border border-gray-100">
          <div className="mb-6">
            <div
              className="upload-area mb-4 border-2 border-dashed border-gray-300 rounded-lg p-8 cursor-pointer transition-all duration-300 hover:border-indigo-500 hover:bg-indigo-50"
              onDrop={handleDrop}
              onDragOver={handleDragOver}
              onClick={() => document.getElementById('file-input')?.click()}
            >
              <i className="bi bi-cloud-upload fs-1 text-indigo-600 mb-3" />
              <p className="text-gray-700 font-medium mb-2">Drag & Drop files here</p>
              <p className="text-sm text-gray-500">PDF, PNG, JPG (max 50MB each)</p>
              <input
                id="file-input"
                type="file"
                multiple
                accept=".pdf,.png,.jpg,.jpeg"
                className="hidden"
                onChange={handleFileSelect}
              />
            </div>
          </div>

          {files.length > 0 && (
            <div className="mb-6">
              <h3 className="text-sm font-medium text-gray-600 mb-3">Selected Files ({files.length})</h3>
              <div className="space-y-2">
                {files.map((file, index) => (
                  <div
                    key={`${file.name}-${index}`}
                    className="flex items-center justify-between p-3 bg-gray-50 rounded border border-gray-100"
                  >
                    <div className="flex items-center space-x-3">
                      <i className="bi bi-file-earmark text-gray-500" />
                      <span className="text-sm text-gray-700 truncate max-w-xs">{file.name}</span>
                    </div>
                    <span className="text-xs text-gray-500">
                      {(file.size / 1024 / 1024).toFixed(2)} MB
                    </span>
                    <button
                      type="button"
                      onClick={() => removeFile(index)}
                      className="text-red-500 hover:text-red-700 p-1"
                    >
                      <i className="bi bi-x-circle" />
                    </button>
                  </div>
                ))}
              </div>
            </div>
          )}

          <div className="flex space-x-2">
            <button
              type="button"
              onClick={handleUpload}
              disabled={files.length === 0 || uploadStatus === 'uploading'}
              className="px-6 py-2 rounded-md font-medium text-white bg-indigo-600 hover:bg-indigo-700 disabled:bg-gray-300 transition-colors duration-200"
            >
              {uploadStatus === 'uploading' ? 'Uploading...' : 'Upload Documents'}
            </button>
          </div>

          {error && (
            <div className="mt-4 p-3 bg-red-50 border border-red-100 rounded text-sm text-red-700">
              {error}
            </div>
          )}

          {successMessage && (
            <div className="mt-4 p-3 bg-green-50 border border-green-100 rounded text-sm text-green-700">
              {successMessage}
            </div>
          )}

          {uploadStatus === 'uploading' && (
            <div className="mt-4">
              <div className="flex justify-between text-sm mb-2">
                <span className="text-gray-600">Uploading...</span>
                <span className="text-indigo-600 font-medium">{uploadProgress}%</span>
              </div>
              <div className="w-full bg-gray-200 rounded-full h-2">
                <div
                  className="bg-indigo-600 h-2 rounded-full"
                  style={{ width: `${uploadProgress}%` }}
                />
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  )
}
