export interface User {
  id: string;
  name: string;
  email: string;
  role: string;
}

export interface Document {
  id: number;
  documentId: string;
  fileName: string;
  fileType: string;
  fileSize: number;
  status: 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED';
  errorMessage?: string;
  retryCount: number;
  uploadedAt: string;
  processedAt?: string;
  extractedText?: string;
  s3Key?: string;
  textractJobId?: string;
}

export interface DashboardStats {
  totalUsers?: number;
  totalDocuments: number;
  pendingDocuments: number;
  processingDocuments: number;
  completedDocuments: number;
  failedDocuments: number;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface RegisterRequest {
  name: string;
  email: string;
  password: string;
}

export interface AuthResponse {
  token: string | null;
  userId: number;
  name: string;
  email: string;
  role: string;
}

export interface UploadUrlResponse {
  uploadUrl: string;
  documentId: string;
  s3Key: string;
}

export interface DocumentResultResponse {
  id?: number;
  documentId: string;
  extractedText: string;
  extractionMetadata: string;
  createdAt: string;
}
