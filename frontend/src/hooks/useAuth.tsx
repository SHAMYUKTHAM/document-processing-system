import React, { createContext, useContext, useState, useEffect } from 'react'
import { authApi } from '../api'
import type { LoginCredentials, RegisterData } from '../api'
import type { AuthResponse, User } from '../types'

interface AuthContextType {
  isAuthenticated: boolean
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

export const AuthProvider = ({ children }: { children: React.ReactNode }) => {
  const [isAuthenticated, setIsAuthenticated] = useState(false)
  const [user, setUser] = useState<User | null>(null)

  useEffect(() => {
    const token = localStorage.getItem('authToken')
    const storedUser = localStorage.getItem('user')
    if (token && storedUser) {
      try {
        setUser(JSON.parse(storedUser) as User)
        setIsAuthenticated(true)
      } catch {
        localStorage.removeItem('authToken')
        localStorage.removeItem('user')
      }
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
    user,
    login,
    logout,
    register,
  }

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
