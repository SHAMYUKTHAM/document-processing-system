import axios, { AxiosError } from 'axios'
import type {
  User,
  AuthResponse,
  UploadUrlResponse,
  DocumentResultResponse,
  DashboardStats,
  DocumentType,
  ExtractionStatus,
  AdminMonitoringResponse,
} from './types'

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1'

export const api = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
})

api.interceptors.request.use((config) => {
  const token = localStorage.getItem('authToken')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

api.interceptors.response.use(
  (response) => response,
  (error: AxiosError) => {
    if (error.response?.status === 401) {
      const requestUrl = error.config?.url || ''
      const isAuthCredentialAttempt =
        requestUrl.includes('/auth/login') || requestUrl.includes('/auth/register')
      if (!isAuthCredentialAttempt && !window.location.pathname.startsWith('/login')) {
        localStorage.removeItem('authToken')
        localStorage.removeItem('user')
        window.location.href = '/login?expired=1'
      }
    }
    return Promise.reject(error)
  }
)

export interface LoginCredentials {
  email: string
  password: string
}

export interface RegisterData {
  name: string
  email: string
  password: string
}

export interface DocumentResponse {
  id: number
  documentId: string
  userId?: number
  fileName: string
  fileType: string
  fileSize: number
  status: string
  errorMessage?: string
  retryCount: number
  uploadedAt: string
  processedAt?: string
  s3Key?: string
  textractJobId?: string
  requestedDocumentType?: DocumentType
  detectedDocumentType?: DocumentType | null
  classificationConfidence?: number | null
  requiresManualReview?: boolean
  classificationReason?: string | null
  processingAttempts?: number
  lastProcessingAttemptAt?: string | null
  nextRetryAt?: string | null
  dlqMoved?: boolean
  extractionStatus?: ExtractionStatus | null
}

export const authApi = {
  login: (credentials: LoginCredentials): Promise<AuthResponse> =>
    api.post<AuthResponse>('/auth/login', credentials).then((res) => res.data),

  register: (data: RegisterData): Promise<AuthResponse> =>
    api.post<AuthResponse>('/auth/register', data).then((res) => res.data),

  getCurrentUser: (): Promise<AuthResponse> =>
    api.get<AuthResponse>('/auth/me').then((res) => res.data),
}

export const documentApi = {
  generateUploadUrl: (
    fileName: string,
    fileType: string,
    fileSize: number,
    documentType?: DocumentType
  ): Promise<UploadUrlResponse> =>
    api
      .post<UploadUrlResponse>('/documents/upload-url', {
        fileName,
        fileType,
        fileSize,
        ...(documentType ? { documentType } : {}),
      })
      .then((res) => res.data),

  confirmUpload: (documentId: string): Promise<void> =>
    api.post(`/documents/${documentId}/confirm-upload`).then(() => undefined),

  getUserDocuments: (
    page = 0,
    size = 10,
    documentType?: DocumentType
  ): Promise<{ content: DocumentResponse[]; totalElements: number }> =>
    api
      .get<{ content: DocumentResponse[]; totalElements: number }>('/documents', {
        params: { page, size, ...(documentType ? { documentType } : {}) },
      })
      .then((res) => res.data),

  getDocument: (documentId: string): Promise<DocumentResponse> =>
    api.get<DocumentResponse>(`/documents/${documentId}`).then((res) => res.data),

  getDocumentStatus: (documentId: string): Promise<DocumentResponse> =>
    api.get<DocumentResponse>(`/documents/${documentId}/status`).then((res) => res.data),

  deleteDocument: (documentId: string): Promise<void> =>
    api.delete(`/documents/${documentId}`).then(() => undefined),

  downloadDocument: async (documentId: string): Promise<void> => {
    const { data } = await api.get<{ downloadUrl: string }>(`/documents/${documentId}/download`)
    if (data?.downloadUrl) {
      window.open(data.downloadUrl, '_blank', 'noopener,noreferrer')
    }
  },

  retryDocument: (documentId: string): Promise<void> =>
    api.post(`/documents/${documentId}/retry`).then(() => undefined),

  getDocumentResult: (documentId: string): Promise<DocumentResultResponse> =>
    api.get<DocumentResultResponse>(`/documents/${documentId}/result`).then((res) => res.data),
}

export const dashboardApi = {
  getStatistics: (): Promise<DashboardStats> =>
    api.get<DashboardStats>('/dashboard/statistics').then((res) => res.data),

  getRecentDocuments: (): Promise<DocumentResponse[]> =>
    api.get<DocumentResponse[]>('/dashboard/recent-documents').then((res) => res.data),
}

export const adminApi = {
  getUsers: (): Promise<User[]> =>
    api.get<Array<{ id: number; name: string; email: string; role: string }>>('/admin/users').then((res) =>
      res.data.map((u) => ({
        id: String(u.id),
        name: u.name,
        email: u.email,
        role: u.role,
      }))
    ),

  getAllDocuments: (): Promise<DocumentResponse[]> =>
    api
      .get<{ content: DocumentResponse[] } | DocumentResponse[]>('/admin/documents', {
        params: { page: 0, size: 100 },
      })
      .then((res) => (Array.isArray(res.data) ? res.data : res.data.content || [])),

  getStatistics: (): Promise<DashboardStats> =>
    api.get<DashboardStats>('/admin/statistics').then((res) => res.data),

  getMonitoringSnapshot: (): Promise<AdminMonitoringResponse> =>
    api.get<AdminMonitoringResponse>('/admin/monitoring').then((res) => res.data),

  retryDocument: (documentId: string): Promise<void> =>
    api.post(`/admin/documents/${documentId}/retry`).then(() => undefined),
}
