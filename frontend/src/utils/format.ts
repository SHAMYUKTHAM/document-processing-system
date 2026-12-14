export const formatFileSize = (bytes?: number | null): string => {
  if (!bytes || bytes <= 0) return '0 KB'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${Math.max(1, Math.round(bytes / 1024))} KB`
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

export const formatTimestamp = (value?: string | null): string => {
  if (!value) return '-'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return date.toLocaleString(undefined, {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  })
}

export const formatShortDate = (value?: string | null): string => {
  if (!value) return '-'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return date.toLocaleDateString(undefined, {
    month: 'short',
    day: 'numeric',
  })
}

export const formatFileTypeLabel = (mimeOrType?: string | null): string => {
  if (!mimeOrType) return 'Unknown'
  const lower = mimeOrType.toLowerCase()
  if (lower.includes('pdf')) return 'PDF'
  if (lower.includes('png')) return 'PNG'
  if (lower.includes('jpeg') || lower.includes('jpg')) return 'JPG'
  return mimeOrType.toUpperCase()
}

export const extractApiErrorMessage = (err: unknown, fallback: string): string => {
  if (typeof err === 'object' && err !== null) {
    const maybeAxios = err as {
      response?: { data?: { error?: string; message?: string }; status?: number }
      message?: string
      code?: string
    }
    if (maybeAxios.response?.status === 401) {
      return 'Session expired or invalid credentials. Please sign in again.'
    }
    if (maybeAxios.response?.data?.error) {
      return maybeAxios.response.data.error
    }
    if (maybeAxios.response?.data?.message) {
      return maybeAxios.response.data.message
    }
    if (maybeAxios.code === 'ERR_NETWORK') {
      return 'Unable to connect to the server. Please verify the backend is running.'
    }
    if (maybeAxios.message) {
      return maybeAxios.message
    }
  }
  return fallback
}
