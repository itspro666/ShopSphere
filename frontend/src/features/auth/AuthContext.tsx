import {
    createContext,
    useContext,
    useEffect,
    useState,
    useCallback,
} from 'react'

import type { ReactNode } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import type { AuthResponse } from './types/auth'

import { authSession } from './services/authSession'
import { api } from '../../services/api/axios'

interface AuthUser {
    userId: string
    email: string
    name?: string
    phoneVerified: boolean
    role: string
}

interface AuthContextType {
    user: AuthUser | null
    isAuthenticated: boolean
    login: (response: AuthResponse) => void
    logout: () => void
}

const AuthContext = createContext<AuthContextType | undefined>(
    undefined,
)

interface AuthProviderProps {
    children: ReactNode
}

export function AuthProvider({ children }: AuthProviderProps) {
    const queryClient = useQueryClient()
    const [user, setUser] = useState<AuthUser | null>(() => {
        if (!authSession.isAuthenticated()) {
            return null
        }

        const auth = authSession.get()

        if (!auth) return null

        return {
            userId: auth.userId,
            email: auth.email,
            phoneVerified: auth.phoneVerified,
            role: auth.role,
        }
    })

    const login = useCallback((response: AuthResponse) => {
        // Private query data must never survive a switch between account identities.
        if (user?.userId !== response.userId) {
            queryClient.clear()
        }
        authSession.save(response)
        setUser({
            userId: response.userId,
            email: response.email,
            phoneVerified: response.phoneVerified,
            role: response.role,
        })
    }, [queryClient, user?.userId])

    const logout = useCallback(() => {
        authSession.clear()
        queryClient.clear()
        setUser(null)
    }, [queryClient])

    // Resolve the canonical registration name from the authenticated profile API.
    // The profile endpoint is authoritative; email/JWT claims are not used as a name fallback.
    useEffect(() => {
        if (!user?.userId) return
        let active = true
        const requestedUserId = user.userId

        api.get<{ id: string; name: string; role: string }>('/api/users/me')
            .then(({ data }) => {
                if (!active || data.id !== requestedUserId) return
                setUser((current) => current?.userId === requestedUserId
                    ? { ...current, name: data.name }
                    : current)
            })
            .catch(() => {
                // Keep the authenticated session usable if profile hydration is temporarily unavailable.
            })

        return () => { active = false }
    }, [user?.userId])

    useEffect(() => {
        if (!user) return

        const interval = window.setInterval(() => {
            if (!authSession.isAuthenticated()) {
                queryClient.clear()
                setUser(null)
            }
        }, 5000)

        return () => window.clearInterval(interval)
    }, [queryClient, user])

    return (
        <AuthContext.Provider
            value={{
                user,
                isAuthenticated: user !== null,
                login,
                logout,
            }}
        >
            {children}
        </AuthContext.Provider>
    )
}

// eslint-disable-next-line react-refresh/only-export-components
export function useAuth() {
    const context = useContext(AuthContext)

    if (!context) {
        throw new Error(
            'useAuth must be used inside an AuthProvider',
        )
    }

    return context
}