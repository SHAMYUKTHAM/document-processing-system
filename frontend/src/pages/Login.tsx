import { useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { useAuth } from '../hooks/useAuth'
import { useTheme } from '../hooks/useTheme'
import { useToast } from '../hooks/useToast'
import { DocFlowLogo } from '../components/landing/DocFlowLogo'
import { extractApiErrorMessage } from '../utils/format'

export const Login = () => {
  const [searchParams] = useSearchParams()
  const sessionExpired = searchParams.get('expired') === '1'
  const savedEmail = localStorage.getItem('rememberedEmail') || ''
  const [formData, setFormData] = useState({ email: savedEmail, password: '' })
  const [rememberMe, setRememberMe] = useState(Boolean(savedEmail))
  const [error, setError] = useState('')
  const [isLoading, setIsLoading] = useState(false)
  const [showPassword, setShowPassword] = useState(false)
  const navigate = useNavigate()
  const { login } = useAuth()
  const { isDark, toggleTheme } = useTheme()
  const toast = useToast()

  const handleChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    setFormData({ ...formData, [e.target.name]: e.target.value })
    if (error) setError('')
  }

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(formData.email.trim())) {
      setError('Please enter a valid email address')
      return
    }
    if (!formData.password) {
      setError('Password is required')
      return
    }

    setIsLoading(true)
    setError('')

    try {
      await login({ email: formData.email.trim(), password: formData.password })
      if (rememberMe) {
        localStorage.setItem('rememberedEmail', formData.email.trim())
      } else {
        localStorage.removeItem('rememberedEmail')
      }
      toast.success('Signed in successfully', 'Welcome back to DocFlow.')
      navigate('/dashboard')
    } catch (err) {
      const msg = extractApiErrorMessage(err, 'Invalid email or password')
      setError(msg)
      toast.error('Sign in failed', msg)
    } finally {
      setIsLoading(false)
    }
  }

  return (
    <div className="min-h-screen bg-[#F8FAFC] dark:bg-slate-950 flex flex-col justify-center px-4 py-10 relative transition-colors">
      <div className="absolute top-4 left-4 right-4 flex items-center justify-between max-w-5xl mx-auto">
        <Link to="/" className="focus:outline-none">
          <DocFlowLogo light={isDark} />
        </Link>
        <button
          type="button"
          onClick={toggleTheme}
          aria-label={isDark ? 'Switch to light mode' : 'Switch to dark mode'}
          className="inline-flex items-center justify-center w-9 h-9 rounded-lg border border-[#E2E8F0] bg-white text-[#64748B] hover:text-[#2563EB] dark:border-slate-800 dark:bg-slate-900 dark:text-slate-300 transition-colors"
        >
          <i className={`bi ${isDark ? 'bi-sun' : 'bi-moon-stars'}`} />
        </button>
      </div>

      <div className="w-full max-w-md mx-auto bg-white dark:bg-slate-900 shadow-sm border border-[#E2E8F0] dark:border-slate-800 rounded-2xl p-8">
        <div className="text-center mb-6">
          <h1 className="text-2xl font-bold text-[#0F172A] dark:text-white">
            Sign in to DocFlow
          </h1>
          <p className="text-sm text-[#64748B] dark:text-slate-400 mt-1">
            Access your document processing workspace
          </p>
        </div>

        {sessionExpired && !error && (
          <div className="mb-4 p-3 rounded-lg bg-amber-50 dark:bg-amber-950/40 border border-amber-200 dark:border-amber-900 text-xs text-amber-800 dark:text-amber-300">
            Your session expired. Please sign in again to continue.
          </div>
        )}

        <form className="space-y-4" onSubmit={handleSubmit} noValidate>
          <div>
            <label
              className="block text-sm font-medium text-[#0F172A] dark:text-slate-300 mb-1.5"
              htmlFor="email"
            >
              Email address
            </label>
            <input
              id="email"
              name="email"
              type="email"
              value={formData.email}
              onChange={handleChange}
              className="w-full px-3.5 py-2.5 text-sm border border-[#E2E8F0] dark:border-slate-700 rounded-lg bg-white dark:bg-slate-800 text-[#0F172A] dark:text-slate-100 placeholder-[#64748B]/70 focus:outline-none focus:ring-2 focus:ring-[#2563EB] focus:border-[#2563EB]"
              placeholder="name@company.com"
              required
              autoComplete="email"
            />
          </div>

          <div>
            <label
              className="block text-sm font-medium text-[#0F172A] dark:text-slate-300 mb-1.5"
              htmlFor="password"
            >
              Password
            </label>
            <div className="relative">
              <input
                id="password"
                name="password"
                type={showPassword ? 'text' : 'password'}
                value={formData.password}
                onChange={handleChange}
                className="w-full px-3.5 py-2.5 pr-10 text-sm border border-[#E2E8F0] dark:border-slate-700 rounded-lg bg-white dark:bg-slate-800 text-[#0F172A] dark:text-slate-100 placeholder-[#64748B]/70 focus:outline-none focus:ring-2 focus:ring-[#2563EB] focus:border-[#2563EB]"
                placeholder="Enter your password"
                required
                autoComplete="current-password"
              />
              <button
                type="button"
                aria-label={showPassword ? 'Hide password' : 'Show password'}
                className="absolute right-3 top-1/2 -translate-y-1/2 text-[#64748B] hover:text-[#0F172A] dark:hover:text-slate-200"
                onClick={() => setShowPassword(!showPassword)}
              >
                <i className={`bi ${showPassword ? 'bi-eye' : 'bi-eye-slash'}`} />
              </button>
            </div>
          </div>

          <div className="flex items-center justify-between text-xs">
            <label className="inline-flex items-center gap-2 text-[#64748B] dark:text-slate-400 cursor-pointer select-none">
              <input
                type="checkbox"
                checked={rememberMe}
                onChange={(e) => setRememberMe(e.target.checked)}
                className="rounded border-[#E2E8F0] text-[#2563EB] focus:ring-[#2563EB]"
              />
              <span>Remember email</span>
            </label>
          </div>

          {error && (
            <div
              role="alert"
              className="p-3 rounded-lg bg-[#FEE2E2] border border-[#FECACA] text-xs font-medium text-[#B91C1C] dark:bg-red-950/60 dark:border-red-900 dark:text-red-300 flex items-center gap-2"
            >
              <i className="bi bi-exclamation-circle-fill flex-shrink-0" />
              <span>{error}</span>
            </div>
          )}

          <button
            type="submit"
            disabled={isLoading}
            className="w-full py-2.5 px-6 rounded-lg text-sm font-semibold text-white bg-[#2563EB] hover:bg-[#1D4ED8] disabled:bg-blue-400 disabled:cursor-not-allowed transition-colors duration-200 inline-flex items-center justify-center gap-2"
          >
            {isLoading && (
              <span className="w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
            )}
            <span>{isLoading ? 'Signing in...' : 'Sign In'}</span>
          </button>
        </form>

        <div className="flex justify-center mt-6 pt-5 border-t border-slate-100 dark:border-slate-800">
          <p className="text-sm text-[#64748B] dark:text-slate-400">
            Don't have an account?{' '}
            <button
              type="button"
              className="text-[#2563EB] hover:text-[#1D4ED8] dark:text-blue-400 font-semibold"
              onClick={() => navigate('/register')}
            >
              Create an account
            </button>
          </p>
        </div>
      </div>
    </div>
  )
}
