import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../hooks/useAuth'
import { useTheme } from '../hooks/useTheme'
import { useToast } from '../hooks/useToast'
import { DocFlowLogo } from '../components/landing/DocFlowLogo'
import { extractApiErrorMessage } from '../utils/format'

export const Register = () => {
  const [formData, setFormData] = useState({
    name: '',
    email: '',
    password: '',
    confirmPassword: '',
  })
  const [error, setError] = useState('')
  const [isLoading, setIsLoading] = useState(false)
  const [showPassword, setShowPassword] = useState(false)
  const [showConfirmPassword, setShowConfirmPassword] = useState(false)
  const navigate = useNavigate()
  const { register } = useAuth()
  const { isDark, toggleTheme } = useTheme()
  const toast = useToast()

  const handleChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    setFormData({ ...formData, [e.target.name]: e.target.value })
    if (error) setError('')
  }

  const validateForm = (): boolean => {
    const name = formData.name.trim()
    const email = formData.email.trim()
    const { password, confirmPassword } = formData

    if (!name || !email || !password || !confirmPassword) {
      setError('All fields are required')
      return false
    }

    if (name.length < 2 || name.length > 255) {
      setError('Name must be between 2 and 255 characters')
      return false
    }

    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) || email.length > 255) {
      setError('Please enter a valid email address')
      return false
    }

    if (password.length < 8 || password.length > 100) {
      setError('Password must be between 8 and 100 characters')
      return false
    }

    if (password !== confirmPassword) {
      setError('Passwords do not match')
      return false
    }

    return true
  }

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    setError('')

    if (!validateForm()) {
      return
    }

    setIsLoading(true)
    try {
      await register({
        name: formData.name.trim(),
        email: formData.email.trim(),
        password: formData.password,
      })
      toast.success('Account created successfully', 'Welcome to DocFlow.')
      navigate('/dashboard')
    } catch (err) {
      const msg = extractApiErrorMessage(err, 'Registration failed')
      setError(msg)
      toast.error('Registration failed', msg)
    } finally {
      setIsLoading(false)
    }
  }

  return (
    <div className="min-h-screen bg-[#F8FAFC] dark:bg-slate-950 flex flex-col justify-center px-4 py-14 relative transition-colors">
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

      <div className="w-full max-w-md mx-auto bg-white dark:bg-slate-900 shadow-sm border border-[#E2E8F0] dark:border-slate-800 rounded-2xl p-8 mt-6">
        <div className="text-center mb-6">
          <h1 className="text-2xl font-bold text-[#0F172A] dark:text-white">
            Create your DocFlow account
          </h1>
          <p className="text-sm text-[#64748B] dark:text-slate-400 mt-1">
            Start uploading and tracking your documents
          </p>
        </div>

        <form className="space-y-4" onSubmit={handleSubmit} noValidate>
          <div>
            <label
              className="block text-sm font-medium text-[#0F172A] dark:text-slate-300 mb-1.5"
              htmlFor="name"
            >
              Full Name
            </label>
            <input
              id="name"
              name="name"
              type="text"
              value={formData.name}
              onChange={handleChange}
              className="w-full px-3.5 py-2.5 text-sm border border-[#E2E8F0] dark:border-slate-700 rounded-lg bg-white dark:bg-slate-800 text-[#0F172A] dark:text-slate-100 placeholder-[#64748B]/70 focus:outline-none focus:ring-2 focus:ring-[#2563EB] focus:border-[#2563EB]"
              placeholder="Enter your full name"
              required
              autoComplete="name"
            />
          </div>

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
                placeholder="Minimum 8 characters"
                required
                autoComplete="new-password"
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
            <p className="mt-1 text-[11px] text-[#64748B] dark:text-slate-400">
              Must be 8–100 characters long.
            </p>
          </div>

          <div>
            <label
              className="block text-sm font-medium text-[#0F172A] dark:text-slate-300 mb-1.5"
              htmlFor="confirmPassword"
            >
              Confirm Password
            </label>
            <div className="relative">
              <input
                id="confirmPassword"
                name="confirmPassword"
                type={showConfirmPassword ? 'text' : 'password'}
                value={formData.confirmPassword}
                onChange={handleChange}
                className="w-full px-3.5 py-2.5 pr-10 text-sm border border-[#E2E8F0] dark:border-slate-700 rounded-lg bg-white dark:bg-slate-800 text-[#0F172A] dark:text-slate-100 placeholder-[#64748B]/70 focus:outline-none focus:ring-2 focus:ring-[#2563EB] focus:border-[#2563EB]"
                placeholder="Re-enter your password"
                required
                autoComplete="new-password"
              />
              <button
                type="button"
                aria-label={showConfirmPassword ? 'Hide confirm password' : 'Show confirm password'}
                className="absolute right-3 top-1/2 -translate-y-1/2 text-[#64748B] hover:text-[#0F172A] dark:hover:text-slate-200"
                onClick={() => setShowConfirmPassword(!showConfirmPassword)}
              >
                <i className={`bi ${showConfirmPassword ? 'bi-eye' : 'bi-eye-slash'}`} />
              </button>
            </div>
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
            <span>{isLoading ? 'Creating account...' : 'Create Account'}</span>
          </button>
        </form>

        <div className="flex justify-center mt-6 pt-5 border-t border-slate-100 dark:border-slate-800">
          <p className="text-sm text-[#64748B] dark:text-slate-400">
            Already have an account?{' '}
            <button
              type="button"
              className="text-[#2563EB] hover:text-[#1D4ED8] dark:text-blue-400 font-semibold"
              onClick={() => navigate('/login')}
            >
              Sign In
            </button>
          </p>
        </div>
      </div>
    </div>
  )
}
