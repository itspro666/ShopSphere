import type { AuthResponse } from '../types/auth'

const SESSION_KEY = 'shopsphere_auth'
const LOGIN_TIME_KEY = 'shopsphere_login_time'

export const authSession = {
    save(auth: AuthResponse): void {
        sessionStorage.setItem(SESSION_KEY, JSON.stringify(auth))
        sessionStorage.setItem(LOGIN_TIME_KEY, Date.now().toString())
    },

    get(): AuthResponse | null {
        const stored = sessionStorage.getItem(SESSION_KEY)

        if (!stored) return null

        try {
            return JSON.parse(stored) as AuthResponse
        } catch {
            this.clear()
            return null
        }
    },

    getToken(): string | null {
        return this.isAuthenticated()
            ? this.get()?.accessToken ?? null
            : null
    },

    clear(): void {
        sessionStorage.removeItem(SESSION_KEY)
        sessionStorage.removeItem(LOGIN_TIME_KEY)
    },

    isAuthenticated(): boolean {
        const auth = this.get()
        const loginTime = Number(
            sessionStorage.getItem(LOGIN_TIME_KEY),
        )

        if (
            !auth?.accessToken ||
            !Number.isFinite(loginTime) ||
            loginTime <= 0 ||
            !Number.isFinite(auth.expiresIn) ||
            auth.expiresIn <= 0
        ) {
            return false
        }

        const expiresAt = loginTime + auth.expiresIn * 1000

        if (Date.now() >= expiresAt) {
            this.clear()
            return false
        }

        return true
    },
}