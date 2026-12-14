import { useState } from 'react'
import { useAuth } from '../hooks/useAuth'
import { useTheme } from '../hooks/useTheme'
import { useToast } from '../hooks/useToast'

interface NotificationPrefs {
  emailNotifications: boolean
  pushNotifications: boolean
}

const getInitialPrefs = (): NotificationPrefs => {
  try {
    const raw = localStorage.getItem('docflowNotificationPrefs')
    if (raw) {
      const parsed = JSON.parse(raw) as Partial<NotificationPrefs>
      return {
        emailNotifications: Boolean(parsed.emailNotifications),
        pushNotifications: parsed.pushNotifications ?? true,
      }
    }
  } catch {
    // Fallback to defaults
  }
  return { emailNotifications: false, pushNotifications: true }
}

export const Settings = () => {
  const { user } = useAuth()
  const { isDark, toggleTheme } = useTheme()
  const toast = useToast()

  const [savedPrefs, setSavedPrefs] = useState<NotificationPrefs>(getInitialPrefs)
  const [prefs, setPrefs] = useState<NotificationPrefs>(savedPrefs)

  const hasChanges =
    prefs.emailNotifications !== savedPrefs.emailNotifications ||
    prefs.pushNotifications !== savedPrefs.pushNotifications

  const handleSavePreferences = (e: React.FormEvent) => {
    e.preventDefault()
    localStorage.setItem('docflowNotificationPrefs', JSON.stringify(prefs))
    setSavedPrefs(prefs)
    toast.success('Settings saved successfully', 'Your notification preferences were updated.')
  }

  const handleCancelChanges = () => {
    setPrefs(savedPrefs)
    toast.info('Changes discarded', 'Reverted to your previously saved preferences.')
  }

  return (
    <div className="space-y-6 max-w-4xl">
      <div>
        <h1 className="text-2xl sm:text-3xl font-bold tracking-tight text-[#0F172A] dark:text-white">
          Settings
        </h1>
        <p className="text-sm text-[#64748B] dark:text-slate-400 mt-1">
          Manage your profile details, security overview, notifications, and workspace theme
        </p>
      </div>

      {/* 1. Profile Settings & 2. Account Information */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <section className="bg-white dark:bg-slate-900 p-6 rounded-xl shadow-xs border border-[#E2E8F0] dark:border-slate-800 space-y-4">
          <div>
            <h2 className="text-base font-semibold text-[#0F172A] dark:text-white">
              Profile Settings
            </h2>
            <p className="text-xs text-[#64748B] dark:text-slate-400 mt-0.5">
              Identity details from your authenticated session
            </p>
          </div>
          <div className="space-y-3">
            <div>
              <label className="block text-xs font-medium text-[#64748B] dark:text-slate-400 mb-1">
                Full Name
              </label>
              <input
                type="text"
                readOnly
                value={user?.name || ''}
                className="w-full px-3.5 py-2 text-sm border border-[#E2E8F0] dark:border-slate-700 rounded-lg bg-[#F8FAFC] dark:bg-slate-800/70 text-[#0F172A] dark:text-slate-200 cursor-not-allowed"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-[#64748B] dark:text-slate-400 mb-1">
                Email Address
              </label>
              <input
                type="email"
                readOnly
                value={user?.email || ''}
                className="w-full px-3.5 py-2 text-sm border border-[#E2E8F0] dark:border-slate-700 rounded-lg bg-[#F8FAFC] dark:bg-slate-800/70 text-[#0F172A] dark:text-slate-200 cursor-not-allowed"
              />
            </div>
            <p className="text-xs text-[#64748B] dark:text-slate-400 bg-[#F8FAFC] dark:bg-slate-800/40 border border-[#E2E8F0] dark:border-slate-800 rounded-lg p-2.5">
              <i className="bi bi-info-circle text-[#2563EB] mr-1.5" />
              Profile editing is read-only until a backend profile-update endpoint is added.
            </p>
          </div>
        </section>

        <section className="bg-white dark:bg-slate-900 p-6 rounded-xl shadow-xs border border-[#E2E8F0] dark:border-slate-800 space-y-4">
          <div>
            <h2 className="text-base font-semibold text-[#0F172A] dark:text-white">
              Account Information
            </h2>
            <p className="text-xs text-[#64748B] dark:text-slate-400 mt-0.5">
              Account identifiers and access role
            </p>
          </div>
          <dl className="divide-y divide-slate-100 dark:divide-slate-800 text-sm">
            <div className="py-2.5 flex justify-between gap-4">
              <dt className="text-[#64748B] dark:text-slate-400">Account ID</dt>
              <dd className="font-mono text-[#0F172A] dark:text-white">{user?.id || '-'}</dd>
            </div>
            <div className="py-2.5 flex justify-between gap-4">
              <dt className="text-[#64748B] dark:text-slate-400">Role</dt>
              <dd className="font-semibold text-[#0F172A] dark:text-white">
                {user?.role || 'CUSTOMER'}
              </dd>
            </div>
            <div className="py-2.5 flex justify-between gap-4">
              <dt className="text-[#64748B] dark:text-slate-400">Authentication</dt>
              <dd className="text-[#15803D] dark:text-emerald-400 font-medium">JWT Active</dd>
            </div>
          </dl>
        </section>
      </div>

      {/* 3. Security Settings */}
      <section className="bg-white dark:bg-slate-900 p-6 rounded-xl shadow-xs border border-[#E2E8F0] dark:border-slate-800 space-y-3">
        <div>
          <h2 className="text-base font-semibold text-[#0F172A] dark:text-white">
            Security Settings
          </h2>
          <p className="text-xs text-[#64748B] dark:text-slate-400 mt-0.5">
            Password and session security status
          </p>
        </div>
        <div className="p-3.5 rounded-lg bg-[#FEF3C7]/60 dark:bg-amber-950/30 border border-[#FDE68A] dark:border-amber-900 text-xs text-[#B45309] dark:text-amber-300 flex items-start gap-2.5">
          <i className="bi bi-shield-lock text-sm mt-0.5 flex-shrink-0" />
          <span>
            Password change is not yet exposed by the backend authentication API. Passwords remain
            BCrypt-hashed server-side and are never stored in browser state.
          </span>
        </div>
      </section>

      {/* 4. Notification Preferences */}
      <form
        onSubmit={handleSavePreferences}
        className="bg-white dark:bg-slate-900 p-6 rounded-xl shadow-xs border border-[#E2E8F0] dark:border-slate-800 space-y-4"
      >
        <div>
          <h2 className="text-base font-semibold text-[#0F172A] dark:text-white">
            Notification Preferences
          </h2>
          <p className="text-xs text-[#64748B] dark:text-slate-400 mt-0.5">
            Configure local workspace notification preferences
          </p>
        </div>

        <div className="space-y-3">
          <div className="flex items-center justify-between p-4 bg-[#F8FAFC] dark:bg-slate-800/60 rounded-lg border border-[#E2E8F0] dark:border-slate-700">
            <div>
              <h3 className="text-sm font-medium text-[#0F172A] dark:text-white">
                Email Notifications
              </h3>
              <p className="text-xs text-[#64748B] dark:text-slate-400 mt-0.5">
                Receive document processing status updates via email
              </p>
            </div>
            <label className="relative inline-flex items-center cursor-pointer">
              <input
                type="checkbox"
                className="sr-only peer"
                checked={prefs.emailNotifications}
                onChange={(e) =>
                  setPrefs((prev) => ({ ...prev, emailNotifications: e.target.checked }))
                }
              />
              <div className="w-11 h-6 bg-slate-300 dark:bg-slate-700 peer-focus:outline-none rounded-full peer peer-checked:after:translate-x-full peer-checked:after:border-white after:content-[''] after:absolute after:top-[2px] after:left-[2px] after:bg-white after:border-slate-300 after:border after:rounded-full after:h-5 after:w-5 after:transition-all peer-checked:bg-[#2563EB]" />
            </label>
          </div>

          <div className="flex items-center justify-between p-4 bg-[#F8FAFC] dark:bg-slate-800/60 rounded-lg border border-[#E2E8F0] dark:border-slate-700">
            <div>
              <h3 className="text-sm font-medium text-[#0F172A] dark:text-white">
                In-App Notifications
              </h3>
              <p className="text-xs text-[#64748B] dark:text-slate-400 mt-0.5">
                Display status toast alerts for uploads and retries
              </p>
            </div>
            <label className="relative inline-flex items-center cursor-pointer">
              <input
                type="checkbox"
                className="sr-only peer"
                checked={prefs.pushNotifications}
                onChange={(e) =>
                  setPrefs((prev) => ({ ...prev, pushNotifications: e.target.checked }))
                }
              />
              <div className="w-11 h-6 bg-slate-300 dark:bg-slate-700 peer-focus:outline-none rounded-full peer peer-checked:after:translate-x-full peer-checked:after:border-white after:content-[''] after:absolute after:top-[2px] after:left-[2px] after:bg-white after:border-slate-300 after:border after:rounded-full after:h-5 after:w-5 after:transition-all peer-checked:bg-[#2563EB]" />
            </label>
          </div>
        </div>

        <div className="flex items-center justify-end gap-2.5 pt-2">
          <button
            type="button"
            disabled={!hasChanges}
            onClick={handleCancelChanges}
            className="px-4 py-2 rounded-lg text-sm font-medium border border-[#E2E8F0] dark:border-slate-700 bg-white dark:bg-slate-800 text-[#0F172A] dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-700 disabled:opacity-40 transition-colors"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={!hasChanges}
            className="px-4 py-2 rounded-lg text-sm font-semibold text-white bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-40 transition-colors"
          >
            Save Changes
          </button>
        </div>
      </form>

      {/* 5. Application Preferences */}
      <section className="bg-white dark:bg-slate-900 p-6 rounded-xl shadow-xs border border-[#E2E8F0] dark:border-slate-800 space-y-4">
        <div>
          <h2 className="text-base font-semibold text-[#0F172A] dark:text-white">
            Application Preferences
          </h2>
          <p className="text-xs text-[#64748B] dark:text-slate-400 mt-0.5">
            Customize workspace appearance
          </p>
        </div>

        <div className="flex justify-between items-center p-4 bg-[#F8FAFC] dark:bg-slate-800/60 rounded-lg border border-[#E2E8F0] dark:border-slate-700">
          <div>
            <h3 className="text-sm font-medium text-[#0F172A] dark:text-white">Theme Mode</h3>
            <p className="text-xs text-[#64748B] dark:text-slate-400 mt-0.5">
              {isDark ? 'Dark mode is currently active' : 'Light mode is currently active'}
            </p>
          </div>
          <button
            type="button"
            onClick={toggleTheme}
            aria-label="Toggle theme"
            className={`relative inline-flex items-center w-12 h-6 rounded-full transition-colors duration-200 ${
              isDark ? 'bg-[#2563EB]' : 'bg-slate-300'
            }`}
          >
            <span
              className={`inline-block w-4 h-4 bg-white rounded-full shadow-xs transform transition-transform duration-200 ${
                isDark ? 'translate-x-7' : 'translate-x-1'
              }`}
            />
          </button>
        </div>
      </section>
    </div>
  )
}
