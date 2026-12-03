import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'

interface NavItemProps {
  label: string
  icon: ReactNode
  href?: string
  active?: boolean
}

export const NavItem = ({ label, icon, href = '#', active = false }: NavItemProps) => {
  return (
    <Link
      to={href}
      className={`
        flex items-center space-x-2 px-3 py-2 rounded-md text-sm transition-colors duration-200
        ${
          active
            ? 'text-indigo-600 font-semibold bg-indigo-50'
            : 'text-gray-600 hover:text-indigo-600 hover:bg-gray-50'
        }
      `}
    >
      {icon}
      <span>{label}</span>
    </Link>
  )
}
