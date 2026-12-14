import React, { createContext, useContext, useState, useEffect } from 'react'
import { authApi } from '../api'
import type { LoginCredentials, RegisterData } from '../api'
import type { AuthResponse, User } from '../types'

interface AuthContextType {
  isAuthenticated: boolean
  authReady: boolean
  user: User | null
  login: (data: LoginCredentials) => Promise<void>
  logout: () => void
  register: (data: RegisterData) => Promise<void>
}

const AuthContext = createContext<AuthContextType | undefined>(undefined)

export const useAuth = () => {
  const context = useContext(AuthContext)
  if (!context) {
    throw new Error('useAuth must be used within AuthProvider')
  }
  return context
}

const toUser = (res: AuthResponse): User => ({
  id: String(res.userId),
  name: res.name,
  email: res.email,
  role: res.role,
})

const isJwtExpiredClientSide = (token: string): boolean => {
  try {
    const parts = token.split('.')
    if (parts.length !== 3) return true
    const payloadJson = atob(parts[1].replace(/-/g, '+').replace(/_/g, '/'))
    const payload = JSON.parse(payloadJson) as { exp?: number }
    if (typeof payload.exp !== 'number') return false
    return payload.exp * 1000 <= Date.now()
  } catch {
    return true
  }
}

export const AuthProvider = ({ children }: { children: React.ReactNode }) => {
  const [isAuthenticated, setIsAuthenticated] = useState(false)
  const [authReady, setAuthReady] = useState(false)
  const [user, setUser] = useState<User | null>(null)

  useEffect(() => {
    let active = true
    const token = localStorage.getItem('authToken')
    const storedUser = localStorage.getItem('user')

    if (!token || !storedUser || isJwtExpiredClientSide(token)) {
      localStorage.removeItem('authToken')
      localStorage.removeItem('user')
      setAuthReady(true)
      return () => {
        active = false
      }
    }

    try {
      setUser(JSON.parse(storedUser) as User)
      setIsAuthenticated(true)
    } catch {
      localStorage.removeItem('authToken')
      localStorage.removeItem('user')
    }
    setAuthReady(true)

    authApi
      .getCurrentUser()
      .then((fresh) => {
        if (!active) return
        const freshUser = toUser(fresh)
        localStorage.setItem('user', JSON.stringify(freshUser))
        setUser(freshUser)
      })
      .catch(() => {
        // 401 is handled globally by the axios interceptor; ignore offline errors
      })

    return () => {
      active = false
    }
  }, [])

  const persistAuth = (res: AuthResponse) => {
    const userData = toUser(res)
    if (res.token) {
      localStorage.setItem('authToken', res.token)
    }
    localStorage.setItem('user', JSON.stringify(userData))
    setUser(userData)
    setIsAuthenticated(true)
    setAuthReady(true)
  }

  const login = async (data: LoginCredentials) => {
    const res = await authApi.login(data)
    persistAuth(res)
  }

  const logout = () => {
    setIsAuthenticated(false)
    setUser(null)
    localStorage.removeItem('authToken')
    localStorage.removeItem('user')
  }

  const register = async (data: RegisterData) => {
    const res = await authApi.register(data)
    persistAuth(res)
  }

  const value: AuthContextType = {
    isAuthenticated,
    authReady,
    user,
    login,
    logout,
    register,
  }

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
