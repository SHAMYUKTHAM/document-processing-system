import { useEffect, useRef, useState } from 'react'
import { Link, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../hooks/useAuth'
import { useTheme } from '../hooks/useTheme'
import { NavItem } from './NavItem'
import { DocFlowLogo } from './landing/DocFlowLogo'

export const Layout = () => {
  const { user, logout } = useAuth()
  const { isDark, toggleTheme } = useTheme()
  const location = useLocation()
  const navigate = useNavigate()

  const [sidebarHovered, setSidebarHovered] = useState(false)
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false)
  const [profileOpen, setProfileOpen] = useState(false)
  const profileRef = useRef<HTMLDivElement>(null)

  const isSidebarExpanded = sidebarHovered || mobileMenuOpen

  useEffect(() => {
    setMobileMenuOpen(false)
    setProfileOpen(false)
  }, [location.pathname])

  useEffect(() => {
    const handleOutsideClick = (event: MouseEvent) => {
      if (profileRef.current && !profileRef.current.contains(event.target as Node)) {
        setProfileOpen(false)
      }
    }
    const handleEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setProfileOpen(false)
        setMobileMenuOpen(false)
      }
    }
    document.addEventListener('mousedown', handleOutsideClick)
    document.addEventListener('keydown', handleEscape)
    return () => {
      document.removeEventListener('mousedown', handleOutsideClick)
      document.removeEventListener('keydown', handleEscape)
    }
  }, [])

  const handleLogout = () => {
    setProfileOpen(false)
    setMobileMenuOpen(false)
    setSidebarHovered(false)
    logout()
    navigate('/login')
  }

  const userInitial = (user?.name?.trim()?.charAt(0) || user?.email?.trim()?.charAt(0) || 'U').toUpperCase()

  const navItems = [
    {
      label: 'Overview',
      href: '/dashboard',
      active: location.pathname === '/dashboard',
      icon: <i className="bi bi-grid-1x2" />,
    },
    {
      label: 'Upload Documents',
      href: '/upload',
      active: location.pathname === '/upload',
      icon: <i className="bi bi-cloud-arrow-up" />,
    },
    {
      label: 'Documents',
      href: '/documents',
      active: location.pathname.startsWith('/documents'),
      icon: <i className="bi bi-file-earmark-text" />,
    },
    {
      label: 'Processing History',
      href: '/history',
      active: location.pathname === '/history',
      icon: <i className="bi bi-clock-history" />,
    },
    ...(user?.role === 'ADMIN'
      ? [
          {
            label: 'Admin Console',
            href: '/admin',
            active: location.pathname === '/admin',
            icon: <i className="bi bi-shield-lock" />,
          },
        ]
      : []),
    {
      label: 'Settings',
      href: '/settings',
      active: location.pathname === '/settings',
      icon: <i className="bi bi-gear" />,
    },
  ]

  return (
    <div className="min-h-screen flex flex-col bg-[#F8FAFC] text-[#0F172A] dark:bg-slate-950 dark:text-slate-100 transition-colors duration-200 overflow-x-hidden">
      {/* Top Navigation Bar */}
      <header className="sticky top-0 z-30 h-16 bg-white border-b border-[#E2E8F0] dark:bg-slate-900 dark:border-slate-800 shadow-xs">
        <div className="h-full px-4 sm:px-6 flex items-center justify-between gap-4">
          {/* Left: Mobile Drawer Button + DocFlow Logo */}
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={() => setMobileMenuOpen((prev) => !prev)}
              aria-label="Toggle navigation menu"
              className="md:hidden inline-flex items-center justify-center w-9 h-9 rounded-lg text-[#64748B] hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800 transition-colors"
            >
              <i className={`bi ${mobileMenuOpen ? 'bi-x-lg' : 'bi-list'} text-lg`} />
            </button>

            <Link to="/dashboard" className="focus:outline-none">
              <DocFlowLogo light={isDark} />
            </Link>
          </div>

          {/* Right: Theme Toggle + Minimal User Profile Dropdown */}
          <div className="flex items-center gap-2 sm:gap-3">
            <button
              type="button"
              onClick={toggleTheme}
              aria-label={isDark ? 'Switch to light mode' : 'Switch to dark mode'}
              title={isDark ? 'Switch to Light Mode' : 'Switch to Dark Mode'}
              className="inline-flex items-center justify-center w-9 h-9 rounded-lg border border-[#E2E8F0] bg-[#F8FAFC] text-[#64748B] hover:bg-slate-100 hover:text-[#2563EB] dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700 dark:hover:text-blue-400 transition-colors"
            >
              <i className={`bi ${isDark ? 'bi-sun' : 'bi-moon-stars'} text-base`} />
            </button>

            <div className="relative" ref={profileRef}>
              <button
                type="button"
                onClick={() => setProfileOpen((prev) => !prev)}
                aria-expanded={profileOpen}
                aria-haspopup="menu"
                className="flex items-center gap-2.5 rounded-lg border border-[#E2E8F0] bg-white px-2.5 py-1.5 hover:bg-[#F8FAFC] dark:border-slate-700 dark:bg-slate-800 dark:hover:bg-slate-700/80 transition-colors"
              >
                <span className="inline-flex items-center justify-center w-7 h-7 rounded-full bg-[#2563EB] text-white text-xs font-semibold">
                  {userInitial}
                </span>
                <span className="hidden sm:inline text-sm font-medium text-[#0F172A] dark:text-slate-100 max-w-[160px] truncate">
                  {user?.name || 'User'}
                </span>
                <i
                  className={`bi bi-chevron-down text-xs text-[#64748B] transition-transform duration-200 ${
                    profileOpen ? 'rotate-180' : ''
                  }`}
                />
              </button>

              <div
                role="menu"
                aria-hidden={!profileOpen}
                className={`absolute right-0 mt-2 w-64 max-w-[calc(100vw-2rem)] origin-top-right rounded-xl border border-[#E2E8F0] bg-white p-4 shadow-lg dark:border-slate-700 dark:bg-slate-900 dark:shadow-black/40 z-50 transition-all duration-200 ease-in-out ${
                  profileOpen
                    ? 'opacity-100 translate-y-0 pointer-events-auto'
                    : 'opacity-0 -translate-y-1 pointer-events-none'
                }`}
              >
                <div className="space-y-2.5">
                  <div>
                    <span className="block text-[11px] font-medium uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                      Name
                    </span>
                    <p className="text-sm font-semibold text-[#0F172A] dark:text-white truncate mt-0.5">
                      {user?.name || 'User'}
                    </p>
                  </div>
                  <div className="pt-2 border-t border-slate-100 dark:border-slate-800">
                    <span className="block text-[11px] font-medium uppercase tracking-wider text-[#64748B] dark:text-slate-400">
                      Email
                    </span>
                    <p className="text-sm text-[#475569] dark:text-slate-300 truncate mt-0.5">
                      {user?.email || 'Not available'}
                    </p>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </header>

      {/* Body: Fixed Rail Spacer + Hover Overlay Sidebar + Main Content */}
      <div className="flex flex-1 min-h-0 relative">
        <div className="hidden md:block w-[4.5rem] flex-shrink-0" aria-hidden="true" />

        {mobileMenuOpen && (
          <div
            className="fixed inset-0 top-16 z-30 bg-slate-900/50 backdrop-blur-[1px] md:hidden"
            onClick={() => setMobileMenuOpen(false)}
          />
        )}

        <aside
          aria-label="Sidebar navigation"
          onMouseEnter={() => setSidebarHovered(true)}
          onMouseLeave={() => setSidebarHovered(false)}
          className={`
            fixed top-16 left-0 z-40 h-[calc(100vh-4rem)] flex flex-col justify-between
            bg-white border-r border-[#E2E8F0] dark:bg-slate-900 dark:border-slate-800
            overflow-hidden transition-all duration-200 ease-in-out
            ${mobileMenuOpen ? 'translate-x-0 w-64 shadow-xl' : '-translate-x-full md:translate-x-0'}
            ${sidebarHovered ? 'md:w-64 md:shadow-xl' : 'md:w-[4.5rem]'}
          `}
        >
          <nav className="p-3 flex flex-col gap-1.5 overflow-x-hidden overflow-y-auto">
            {navItems.map((item) => (
              <NavItem
                key={item.href}
                label={item.label}
                href={item.href}
                active={item.active}
                icon={item.icon}
                expanded={isSidebarExpanded}
                onClick={() => setMobileMenuOpen(false)}
              />
            ))}
          </nav>

          <div className="p-3 border-t border-[#E2E8F0] dark:border-slate-800">
            <button
              type="button"
              onClick={handleLogout}
              className="flex items-center w-full px-3 py-2.5 rounded-lg text-sm font-medium overflow-hidden transition-colors duration-200 text-[#B91C1C] hover:bg-[#FEE2E2]/70 dark:text-red-400 dark:hover:bg-red-950/40"
            >
              <span className="w-6 h-6 flex items-center justify-center flex-shrink-0 text-base">
                <i className="bi bi-box-arrow-right" />
              </span>
              <span
                className={`whitespace-nowrap overflow-hidden transition-all duration-200 ${
                  isSidebarExpanded ? 'ml-3 opacity-100 max-w-[160px]' : 'ml-0 opacity-0 max-w-0'
                }`}
              >
                Logout
              </span>
            </button>
          </div>
        </aside>

        <main className="flex-1 min-w-0 bg-[#F8FAFC] dark:bg-slate-950">
          <div className="mx-auto w-full max-w-7xl px-4 sm:px-6 lg:px-8 py-6">
            <Outlet />
          </div>
        </main>
      </div>
    </div>
  )
}
