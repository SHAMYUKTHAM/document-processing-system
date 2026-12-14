import React, { createContext, useCallback, useContext, useState } from 'react'

export type ToastVariant = 'success' | 'error' | 'warning' | 'info'

interface ToastItem {
  id: number
  title: string
  description?: string
  variant: ToastVariant
}

interface ToastContextType {
  showToast: (variant: ToastVariant, title: string, description?: string) => void
  success: (title: string, description?: string) => void
  error: (title: string, description?: string) => void
  warning: (title: string, description?: string) => void
  info: (title: string, description?: string) => void
}

const ToastContext = createContext<ToastContextType | undefined>(undefined)

const variantStyles: Record<ToastVariant, { container: string; icon: string }> = {
  success: {
    container:
      'bg-[#DCFCE7] text-[#15803D] border-[#BBF7D0] dark:bg-emerald-950/95 dark:text-emerald-200 dark:border-emerald-800',
    icon: 'bi-check-circle-fill',
  },
  error: {
    container:
      'bg-[#FEE2E2] text-[#B91C1C] border-[#FECACA] dark:bg-red-950/95 dark:text-red-200 dark:border-red-800',
    icon: 'bi-exclamation-circle-fill',
  },
  warning: {
    container:
      'bg-[#FEF3C7] text-[#B45309] border-[#FDE68A] dark:bg-amber-950/95 dark:text-amber-200 dark:border-amber-800',
    icon: 'bi-exclamation-triangle-fill',
  },
  info: {
    container:
      'bg-[#DBEAFE] text-[#1D4ED8] border-[#BFDBFE] dark:bg-blue-950/95 dark:text-blue-200 dark:border-blue-800',
    icon: 'bi-info-circle-fill',
  },
}

export const ToastProvider = ({ children }: { children: React.ReactNode }) => {
  const [toasts, setToasts] = useState<ToastItem[]>([])

  const dismissToast = useCallback((id: number) => {
    setToasts((prev) => prev.filter((t) => t.id !== id))
  }, [])

  const showToast = useCallback(
    (variant: ToastVariant, title: string, description?: string) => {
      const id = Date.now() + Math.floor(Math.random() * 1000)
      setToasts((prev) => [...prev.slice(-3), { id, title, description, variant }])
      window.setTimeout(() => {
        dismissToast(id)
      }, 4500)
    },
    [dismissToast]
  )

  const value: ToastContextType = {
    showToast,
    success: (title, description) => showToast('success', title, description),
    error: (title, description) => showToast('error', title, description),
    warning: (title, description) => showToast('warning', title, description),
    info: (title, description) => showToast('info', title, description),
  }

  return (
    <ToastContext.Provider value={value}>
      {children}
      <div
        aria-live="polite"
        className="fixed bottom-4 right-4 z-50 flex flex-col gap-2.5 max-w-sm w-[calc(100vw-2rem)] pointer-events-none"
      >
        {toasts.map((toast) => {
          const style = variantStyles[toast.variant]
          return (
            <div
              key={toast.id}
              role="status"
              className={`pointer-events-auto flex items-start gap-3 rounded-xl border px-4 py-3 shadow-lg transition-all duration-200 ${style.container}`}
            >
              <i className={`bi ${style.icon} text-base mt-0.5 flex-shrink-0`} />
              <div className="min-w-0 flex-1">
                <p className="text-sm font-semibold leading-snug">{toast.title}</p>
                {toast.description && (
                  <p className="text-xs opacity-90 mt-0.5 leading-snug">{toast.description}</p>
                )}
              </div>
              <button
                type="button"
                onClick={() => dismissToast(toast.id)}
                aria-label="Dismiss notification"
                className="opacity-70 hover:opacity-100 p-0.5"
              >
                <i className="bi bi-x text-base" />
              </button>
            </div>
          )
        })}
      </div>
    </ToastContext.Provider>
  )
}

export const useToast = () => {
  const context = useContext(ToastContext)
  if (!context) {
    throw new Error('useToast must be used within ToastProvider')
  }
  return context
}
