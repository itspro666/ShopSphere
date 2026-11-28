import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { LoaderCircle } from 'lucide-react'
import AuthShell from '../components/AuthShell'
import { authService } from '../services/authService'
import { useAuth } from '../AuthContext'

export default function OAuthCallbackPage() {
    const navigate = useNavigate()
    const { login } = useAuth()
    const exchangeStarted = useRef(false)
    const [error, setError] = useState(() => new URLSearchParams(window.location.hash.slice(1)).get('code') ? '' : 'The social sign-in could not be completed. Please try again.')

    useEffect(() => {
        if (exchangeStarted.current) return
        exchangeStarted.current = true
        const code = new URLSearchParams(window.location.hash.slice(1)).get('code')

        // Remove the short-lived authorization code from browser history immediately.
        window.history.replaceState({}, document.title, window.location.pathname)

        if (!code) return

        authService.exchangeOAuthCode({ code })
            .then(response => {
                login(response)
                navigate(response.role === 'ADMIN' ? '/admin' : '/', { replace: true })
            })
            .catch(() => {
                setError('The sign-in code is invalid or expired. Please try again.')
            })
    }, [login, navigate])

    return (
        <AuthShell variant="login" eyebrow="SECURE SIGN-IN" title="Finishing sign-in."
            description="We're securely connecting your account to ShopSphere."
            footer={<p>Having trouble? <a href="/login">Return to sign in</a></p>}>
            {error
                ? <div className="ss-alert ss-alert-error" role="alert">{error}</div>
                : <div className="ss-small-note" role="status"><LoaderCircle className="ss-spin" size={20} /> Please wait while we finish signing you in.</div>}
        </AuthShell>
    )
}
