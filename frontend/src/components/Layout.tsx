import { useState } from 'react'
import { Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../hooks/useAuth'
import { NavItem } from './NavItem'

export const Layout = () => {
  const { user, logout } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()
  const [darkMode, setDarkMode] = useState(false)

  const toggleDarkMode = () => {
    const next = !darkMode
    setDarkMode(next)
    document.documentElement.classList.toggle('dark', next)
  }

  const handleLogout = () => {
    logout()
    navigate('/login')
  }

  return (
    <div className="flex flex-col min-h-screen bg-gray-100">
      <nav className="bg-white shadow-sm border-b border-gray-200">
        <div className="container mx-auto px-4 py-3 flex flex-wrap justify-between items-center gap-4">
          <div className="flex items-center space-x-6">
            <div className="text-lg font-bold text-gray-800 flex items-center">
              <i className="bi bi-file-earmark-text-fill text-indigo-600 me-2" />
              <span>Document Processing System</span>
            </div>
            <div className="hidden md:flex items-center space-x-1">
              <NavItem
                label="Dashboard"
                href="/dashboard"
                active={location.pathname === '/dashboard'}
                icon={<i className="bi bi-speedometer2" />}
              />
              <NavItem
                label="Upload"
                href="/upload"
                active={location.pathname === '/upload'}
                icon={<i className="bi bi-cloud-upload" />}
              />
              <NavItem
                label="Documents"
                href="/documents"
                active={location.pathname.startsWith('/documents')}
                icon={<i className="bi bi-collection" />}
              />
              <NavItem
                label="History"
                href="/history"
                active={location.pathname === '/history'}
                icon={<i className="bi bi-clock-history" />}
              />
              <NavItem
                label="Settings"
                href="/settings"
                active={location.pathname === '/settings'}
                icon={<i className="bi bi-gear" />}
              />
              {user?.role === 'ADMIN' && (
                <NavItem
                  label="Admin"
                  href="/admin"
                  active={location.pathname === '/admin'}
                  icon={<i className="bi bi-shield-lock" />}
                />
              )}
            </div>
          </div>

          <div className="flex items-center space-x-4">
            <button
              type="button"
              onClick={toggleDarkMode}
              title="Toggle theme"
              className="p-2 rounded-md text-gray-600 hover:text-indigo-600 hover:bg-gray-100"
            >
              <i className={`bi ${darkMode ? 'bi-sun' : 'bi-moon-stars'}`} />
            </button>
            <div className="flex items-center space-x-2 text-sm text-gray-700">
              <i className="bi bi-person-circle text-lg text-indigo-600" />
              <span className="font-medium">{user?.name || 'User'}</span>
            </div>
            <button
              type="button"
              onClick={handleLogout}
              className="px-3 py-1.5 text-sm font-medium text-red-600 border border-red-200 rounded-md hover:bg-red-50 transition-colors"
            >
              Logout
            </button>
          </div>
        </div>
      </nav>

      <main className="flex-1">
        <Outlet />
      </main>
    </div>
  )
}
