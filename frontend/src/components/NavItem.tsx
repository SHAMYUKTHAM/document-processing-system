import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'

interface NavItemProps {
  label: string
  icon: ReactNode
  href?: string
  active?: boolean
  expanded?: boolean
  onClick?: () => void
}

export const NavItem = ({
  label,
  icon,
  href = '#',
  active = false,
  expanded = false,
  onClick,
}: NavItemProps) => {
  return (
    <Link
      to={href}
      onClick={onClick}
      className={`
        flex items-center w-full px-3 py-2.5 rounded-lg text-sm font-medium overflow-hidden transition-colors duration-200
        ${
          active
            ? 'bg-blue-50 text-blue-600 dark:bg-blue-950/70 dark:text-blue-400 shadow-xs'
            : 'text-slate-600 hover:bg-slate-200/70 hover:text-slate-900 dark:text-slate-400 dark:hover:bg-slate-800/70 dark:hover:text-slate-100'
        }
      `}
    >
      <span
        className={`w-6 h-6 flex items-center justify-center flex-shrink-0 text-base ${
          active ? 'text-blue-600 dark:text-blue-400' : ''
        }`}
      >
        {icon}
      </span>

      <span
        className={`whitespace-nowrap overflow-hidden transition-all duration-200 ${
          expanded ? 'ml-3 opacity-100 max-w-[160px]' : 'ml-0 opacity-0 max-w-0'
        }`}
      >
        {label}
      </span>
    </Link>
  )
}
