import { useState, useEffect } from 'react'
import './App.css'

interface User {
  id: string;
  name: string;
  email: string;
  role: string;
  token: string;
}

interface Document {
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
}

interface DashboardStats {
  totalDocuments: number;
  pendingDocuments: number;
  processingDocuments: number;
  completedDocuments: number;
  failedDocuments: number;
}

function App() {
  const [user, setUser] = useState<User | null>(null);
  const [currentView, setCurrentView] = useState<'login' | 'register' | 'dashboard' | 'admin'>('dashboard');
  const [documents, setDocuments] = useState<Document[]>([]);
  const [stats, setStats] = useState<DashboardStats>({
    totalDocuments: 0,
    pendingDocuments: 0,
    processingDocuments: 0,
    completedDocuments: 0,
    failedDocuments: 0
  });
  const [uploadFile, setUploadFile] = useState<File | null>(null);
  const [uploadStatus, setUploadStatus] = useState<'idle' | 'uploading' | 'processing' | 'complete'>('idle');
  const [searchTerm, setSearchTerm] = useState('');

  useEffect(() => {
    const token = localStorage.getItem('authToken');
    const storedUser = localStorage.getItem('user');
    if (token && storedUser) {
      setUser(JSON.parse(storedUser));
    }
  }, []);

  const handleLogin = (email: string, password: string) => {
    console.log('Login:', email, password);
  };

  const handleRegister = (name: string, email: string, password: string) => {
    console.log('Register:', name, email, password);
  };

  const handleLogout = () => {
    localStorage.removeItem('authToken');
    localStorage.removeItem('user');
    setUser(null);
  };

  const handleFileUpload = (file: File) => {
    setUploadFile(file);
    setUploadStatus('uploading');
    console.log('Uploading:', file.name);
  };

  const getStatusBadge = (status: string) => {
    const statusClasses = {
      PENDING: 'status-pending',
      PROCESSING: 'status-processing',
      COMPLETED: 'status-completed',
      FAILED: 'status-failed'
    };
    const classNames = statusClasses[status as keyof typeof statusClasses] || '';
    return (
      <span className={`badge ${classNames}`}>{status}</span>
    );
  };

  const formatBytes = (bytes: number) => {
    if (bytes === 0) return '0 Bytes';
    const k = 1024;
    const sizes = ['Bytes', 'KB', 'MB', 'GB'];
    const i = Math.floor(Math.log(bytes) / Math.log(k));
    return parseFloat((bytes / Math.pow(k, i)).toFixed(2)) + ' ' + sizes[i];
  };

  const renderLogin = () => (
    <div className="container py-5">
      <div className="row justify-content-center">
        <div className="col-md-6 col-lg-5">
          <div className="card">
            <div className="card-header bg-primary text-white">
              <h4 className="mb-0">Login</h4>
            </div>
            <div className="card-body">
              <form onSubmit={(e) => { e.preventDefault(); handleLogin('test@test.com', 'password'); }}>
                <div className="mb-3">
                  <label>Email</label>
                  <input type="email" className="form-control" placeholder="Enter email" required />
                </div>
                <div className="mb-3">
                  <label>Password</label>
                  <input type="password" className="form-control" placeholder="Enter password" required />
                </div>
                <button type="submit" className="btn btn-primary w-100">Login</button>
              </form>
              <hr className="my-3">
              <p className="text-center mb-0">Don't have an account? <a href="#" onClick={() => setCurrentView('register')}>Register</a></p>
            </div>
          </div>
        </div>
      </div>
    </div>
  );

  const renderRegister = () => (
    <div className="container py-5">
      <div className="row justify-content-center">
        <div className="col-md-6 col-lg-5">
          <div className="card">
            <div className="card-header bg-primary text-white">
              <h4 className="mb-0">Register</h4>
            </div>
            <div className="card-body">
              <form onSubmit={(e) => { e.preventDefault(); handleRegister('User', 'user@test.com', 'password123'); }}>
                <div className="mb-3">
                  <label>Name</label>
                  <input type="text" className="form-control" placeholder="Enter name" required />
                </div>
                <div className="mb-3">
                  <label>Email</label>
                  <input type="email" className="form-control" placeholder="Enter email" required />
                </div>
                <div className="mb-3">
                  <label>Password</label>
                  <input type="password" className="form-control" placeholder="Enter password" required />
                </div>
                <button type="submit" className="btn btn-primary w-100">Register</button>
              </form>
              <hr className="my-3">
              <p className="text-center mb-0">Already have an account? <a href="#" onClick={() => setCurrentView('login')}>Login</a></p>
            </div>
          </div>
        </div>
      </div>
    </div>
  );

  const renderDashboard = () => (
    <div className="container-fluid py-4">
      <div className="d-flex justify-content-between align-items-center mb-4">
        <h2>Customer Dashboard</h2>
        <div>
          <button className="btn btn-outline-primary me-2" onClick={handleLogout}>Logout</button>
        </div>
      </div>

      {/* Stats Cards */}
      <div className="row mb-4">
        <div className="col-md-12">
          <div className="card">
            <div className="card-body">
              <h5 className="card-title">Your Documents</h5>
              <div className="row">
                <div className="col-md-3">
                  <div className="text-center p-3 bg-light rounded">
                    <i className="bi bi-collection fs-1 text-primary"></i>
                    <p className="mt-2 mb-0">Total</p>
                    <h4>{documents.length}</h4>
                  </div>
                </div>
                <div className="col-md-3">
                  <div className="text-center p-3 bg-light rounded">
                    <i className="bi bi-clock fs-1 text-warning"></i>
                    <p className="mt-2 mb-0">Pending</p>
                    <h4>{documents.filter(d => d.status === 'PENDING').length}</h4>
                  </div>
                </div>
                <div className="col-md-3">
                  <div className="text-center p-3 bg-light rounded">
                    <i className="bi bi-arrow-clockwise fs-1 text-info"></i>
                    <p className="mt-2 mb-0">Processing</p>
                    <h4>{documents.filter(d => d.status === 'PROCESSING').length}</h4>
                  </div>
                </div>
                <div className="col-md-3">
                  <div className="text-center p-3 bg-light rounded">
                    <i className="bi bi-check-circle fs-1 text-success"></i>
                    <p className="mt-2 mb-0">Completed</p>
                    <h4>{documents.filter(d => d.status === 'COMPLETED').length}</h4>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Upload Area */}
      <div className="row mb-4">
        <div className="col-md-6">
          <div className="card">
            <div className="card-header">
              <h5 class="card-title">Upload Document</h5>
            </div>
            <div className="card-body">
              <div
                className="upload-area"
                onDrop={(e) => { e.preventDefault(); if (e.dataTransfer.files[0]) handleFileUpload(e.dataTransfer.files[0]); }}
                onDragOver={(e) => { e.preventDefault(); }}
                onClick={() => document.querySelector('input[type="file"]')?.click()}
              >
                <i className="bi bi-cloud-upload fs-1 mb-2"></i>
                <h6>Drag & Drop or Click to Upload</h6>
                <p className="text-muted">Supported: PDF, PNG, JPG (max 50MB)</p>
                <input
                  type="file"
                  accept=".pdf,.png,.jpg,.jpeg"
                  style={{ display: 'none' }}
                  onChange={(e) => { if (e.target.files?.[0]) handleFileUpload(e.target.files[0]); }}
                />
              </div>
              {uploadStatus !== 'idle' && (
                <div className="mt-3">
                  <p>File: {uploadFile?.name}</p>
                  <p>Status: {uploadStatus}</p>
                </div>
              )}
            </div>
          </div>
        </div>
      </div>

      {/* Documents Table */}
      <div className="row">
        <div className="col-md-12">
          <div className="card">
            <div className="card-header">
              <h5 class="card-title">Documents</h5>
              <input
                type="text"
                className="form-control w-25 d-inline-block ms-auto"
                placeholder="Search documents..."
                value={searchTerm}
                onChange={(e) => setSearchTerm(e.target.value)}
              />
            </div>
            <div className="card-body">
              <table className="table table-hover">
                <thead>
                  <tr>
                    <th>Document ID</th>
                    <th>File Name</th>
                    <th>Type</th>
                    <th>Size</th>
                    <th>Status</th>
                    <th>Uploaded</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {[].map((doc: any) => (
                    <tr key={doc.id}>
                      <td>{doc.documentId}</td>
                      <td>{doc.fileName}</td>
                      <td>{doc.fileType}</td>
                      <td>{formatBytes(doc.fileSize)}</td>
                      <td>{getStatusBadge(doc.status)}</td>
                      <td>{new Date(doc.uploadedAt).toLocaleDateString()}</td>
                      <td>
                        <button className="btn btn-sm btn-outline-primary">View</button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </div>
    </div>
  );

  const renderAdminDashboard = () => (
    <div className="container-fluid py-4">
      <div className="d-flex justify-content-between align-items-center mb-4">
        <h2>Admin Dashboard</h2>
        <button className="btn btn-outline-danger" onClick={handleLogout}>Logout</button>
      </div>

      {/* Stats Summary */}
      <div className="row mb-4">
        <div className="col-12">
          <div className="card">
            <div className="card-body">
              <h5 className="card-title">System Overview</h5>
              <div className="row">
                <div className="col-md-2">
                  <div className="text-center p-3">
                    <i className="bi bi-bar-chart fs-1 text-primary"></i>
                    <p className="mt-2 mb-0">Total</p>
                    <h4>{stats.totalDocuments}</h4>
                  </div>
                </div>
                <div className="col-md-2">
                  <div className="text-center p-3">
                    <i className="bi bi-clock-fill fs-1 text-warning"></i>
                    <p className="mt-2 mb-0">Pending</p>
                    <h4>{stats.pendingDocuments}</h4>
                  </div>
                </div>
                <div className="col-md-2">
                  <div className="text-center p-3">
                    <i className="bi bi-arrow-clockwise fs-1 text-info"></i>
                    <p className="mt-2 mb-0">Processing</p>
                    <h4>{stats.processingDocuments}</h4>
                  </div>
                </div>
                <div className="col-md-2">
                  <div className="text-center p-3">
                    <i className="bi bi-check-circle-fill fs-1 text-success"></i>
                    <p className="mt-2 mb-0">Completed</p>
                    <h4>{stats.completedDocuments}</h4>
                  </div>
                </div>
                <div className="col-md-2">
                  <div className="text-center p-3">
                    <i className="bi bi-x-circle-fill fs-1 text-danger"></i>
                    <p className="mt-2 mb-0">Failed</p>
                    <h4>{stats.failedDocuments}</h4>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Documents Management */}
      <div className="row">
        <div className="col-12">
          <div className="card">
            <div className="card-header">
              <h5 class="card-title">Document Management</h5>
            </div>
            <div className="card-body">
              <table className="table table-hover">
                <thead>
                  <tr>
                    <th>ID</th>
                    <th>User</th>
                    <th>Filename</th>
                    <th>Type</th>
                    <th>Status</th>
                    <th>Retry</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {[].map((doc: any) => (
                    <tr key={doc.id}>
                      <td>{doc.documentId}</td>
                      <td>User {doc.userId}</td>
                      <td>{doc.fileName}</td>
                      <td>{doc.fileType}</td>
                      <td>{getStatusBadge(doc.status)}</td>
                      <td>{doc.retryCount}</td>
                      <td>
                        {doc.status === 'FAILED' && (
                          <button className="btn btn-sm btn-success">Retry</button>
                        )}
                        <button className="btn btn-sm btn-outline-primary">View</button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </div>
    </div>
  );

  return (
    <>
      {currentView === 'login' && renderLogin()}
      {currentView === 'register' && renderRegister()}
      {currentView === 'dashboard' && renderDashboard()}
      {currentView === 'admin' && renderAdminDashboard()}
    </>
  );
}

export default App;