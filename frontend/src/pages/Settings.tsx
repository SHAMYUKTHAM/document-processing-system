import { useState } from 'react'

export const Settings = () => {
  const [theme, setTheme] = useState('light')
  const [notifications, setNotifications] = useState(true)
  const [emailNotifications, setEmailNotifications] = useState(false)

  const toggleTheme = () => {
    const newTheme = theme === 'light' ? 'dark' : 'light'
    setTheme(newTheme)
    document.documentElement.classList.toggle('dark', newTheme === 'dark')
  }

  return (
    <div className="min-h-screen bg-gray-100 py-6">
      <div className="container mx-auto px-4">
        <div className="mb-6">
          <h1 className="text-3xl font-bold text-gray-800 mb-1">Settings</h1>
          <p className="text-gray-600">Manage your account preferences</p>
        </div>

        <div className="bg-white p-6 rounded-lg shadow-sm border border-gray-100 max-w-2xl">
          <div className="space-y-6">
            <div className="flex justify-between items-center p-4 bg-gray-50 rounded border border-gray-100">
              <div>
                <h3 className="font-medium text-gray-800">Theme</h3>
                <p className="text-sm text-gray-500">Light or dark mode</p>
              </div>
              <button
                onClick={toggleTheme}
                className={`relative inline-block w-12 h-6 rounded-full ${theme === 'light' ? 'bg-gray-300' : 'bg-indigo-600'} transition-colors duration-300`}
              >
                <span className={`absolute top-1 left-1 ${theme === 'light' ? 'right-1' : 'left-1'} w-4 h-4 bg-white rounded-full transition-transform duration-300`} />
              </button>
            </div>

            <div className="flex items-center justify-between p-4 bg-gray-50 rounded border border-gray-100">
              <div>
                <h3 className="font-medium text-gray-800">Email Notifications</h3>
                <p className="text-sm text-gray-500">Receive updates via email</p>
              </div>
              <label className="relative inline-flex items-center cursor-pointer">
                <input
                  type="checkbox"
                  className="sr-only peer"
                  checked={emailNotifications}
                  onChange={(e) => setEmailNotifications(e.target.checked)}
                />
                <div className="w-11 h-6 bg-gray-200 peer-focus:outline-none rounded-full peer peer-checked:after:translate-x-full peer-checked:after:border-white after:content-[''] after:absolute after:top-[2px] after:left-[2px] after:bg-white after:border-gray-300 after:border after:rounded-full after:h-5 after:w-5 after:transition-all peer-checked:bg-indigo-600"></div>
              </label>
            </div>

            <div className="flex items-center justify-between p-4 bg-gray-50 rounded border border-gray-100">
              <div>
                <h3 className="font-medium text-gray-800">Push Notifications</h3>
                <p className="text-sm text-gray-500">Get notified on processing updates</p>
              </div>
              <label className="relative inline-flex items-center cursor-pointer">
                <input
                  type="checkbox"
                  className="sr-only peer"
                  checked={notifications}
                  onChange={(e) => setNotifications(e.target.checked)}
                />
                <div className="w-11 h-6 bg-gray-200 peer-focus:outline-none rounded-full peer peer-checked:after:translate-x-full peer-checked:after:border-white after:content-[''] after:absolute after:top-[2px] after:left-[2px] after:bg-white after:border-gray-300 after:border after:rounded-full after:h-5 after:w-5 after:transition-all peer-checked:bg-indigo-600"></div>
              </label>
            </div>

            <div className="pt-6 border-t border-gray-100">
              <h3 className="font-medium text-gray-800 mb-4">Account</h3>
              <button className="text-red-600 hover:text-red-700 font-medium">Delete Account</button>
            </div>
          </div>
        </div>
      </div>
    </div>
  )
}