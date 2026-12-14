export type DocumentType =
  | 'AUTO'
  | 'INVOICE'
  | 'RESUME'
  | 'MARKSHEET'
  | 'OTHER';

export type ExtractionStatus =
  | 'COMPLETED'
  | 'PARTIAL'
  | 'NEEDS_REVIEW'
  | 'FAILED';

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
  requestedDocumentType?: DocumentType;
  detectedDocumentType?: DocumentType | null;
  classificationConfidence?: number | null;
  requiresManualReview?: boolean;
  classificationReason?: string | null;
  processingAttempts?: number;
  lastProcessingAttemptAt?: string | null;
  nextRetryAt?: string | null;
  dlqMoved?: boolean;
  extractionStatus?: ExtractionStatus | null;
}

export interface AdminMonitoringResponse {
  pendingCount: number;
  processingCount: number;
  completedCount: number;
  failedCount: number;
  dlqCount: number;
  scheduledRetryCount: number;
  metrics: Record<string, number>;
  attentionDocuments: Document[];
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

export interface UploadUrlRequest {
  fileName: string;
  fileType: string;
  fileSize: number;
  documentType?: DocumentType;
}

export interface UploadUrlResponse {
  uploadUrl: string;
  documentId: string;
  s3Key: string;
}

export interface InvoiceLineItem {
  description?: string | null;
  quantity?: number | string | null;
  unitPrice?: number | string | null;
  amount?: number | string | null;
}

export interface InvoiceExtractedData {
  invoiceNumber?: string | null;
  invoiceDate?: string | null;
  dueDate?: string | null;
  vendorName?: string | null;
  vendorAddress?: string | null;
  vendorTaxId?: string | null;
  customerName?: string | null;
  customerAddress?: string | null;
  currency?: string | null;
  subtotal?: number | string | null;
  taxAmount?: number | string | null;
  totalAmount?: number | string | null;
  paymentTerms?: string | null;
  lineItems?: InvoiceLineItem[];
}

export interface EducationEntry {
  institution?: string | null;
  degree?: string | null;
  fieldOfStudy?: string | null;
  startYear?: string | null;
  endYear?: string | null;
  gradeOrPercentage?: string | null;
}

export interface WorkExperienceEntry {
  company?: string | null;
  designation?: string | null;
  startDate?: string | null;
  endDate?: string | null;
  description?: string | null;
}

export interface ResumeExtractedData {
  candidateName?: string | null;
  email?: string | null;
  phone?: string | null;
  location?: string | null;
  professionalSummary?: string | null;
  technicalSkills?: string[];
  programmingLanguages?: string[];
  frameworks?: string[];
  databases?: string[];
  education?: EducationEntry[];
  workExperience?: WorkExperienceEntry[];
  certifications?: string[];
  projects?: string[];
}

export interface MarksheetSubject {
  subjectCode?: string | null;
  subjectName?: string | null;
  internalMarks?: number | string | null;
  externalMarks?: number | string | null;
  totalMarks?: number | string | null;
  maximumMarks?: number | string | null;
  grade?: string | null;
  result?: string | null;
}

export interface MarksheetExtractedData {
  studentName?: string | null;
  registerNumber?: string | null;
  institutionName?: string | null;
  examinationName?: string | null;
  academicYear?: string | null;
  semester?: string | null;
  subjects?: MarksheetSubject[];
  totalMarks?: number | string | null;
  maximumMarks?: number | string | null;
  percentage?: number | string | null;
  grade?: string | null;
  result?: string | null;
}

export interface DocumentResultResponse {
  id?: number;
  documentId: string;
  extractedText: string;
  extractionMetadata: string;
  createdAt: string;
  documentType?: DocumentType;
  schemaVersion?: string;
  requestedDocumentType?: DocumentType;
  detectedDocumentType?: DocumentType | null;
  classificationConfidence?: number | null;
  requiresManualReview?: boolean;
  classificationReason?: string | null;
  extractionStatus?: ExtractionStatus | null;
  extractedData?: Record<string, unknown> | null;
  missingFields?: string[];
  validationWarnings?: string[];
}
