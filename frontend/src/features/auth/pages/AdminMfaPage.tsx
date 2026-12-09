import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import axios from 'axios'
import { ArrowRight, Copy, LoaderCircle, ShieldCheck } from 'lucide-react'
import AuthShell from '../components/AuthShell'
import { authService } from '../services/authService'
import { useAuth } from '../AuthContext'
import type { AdminMfaEnrollmentStart, AuthResponse } from '../types/auth'

type MfaMode = 'ENROLLMENT' | 'CHALLENGE'
interface MfaRouteState {
    ticket?: string
    mode?: MfaMode
}

export default function AdminMfaPage() {
    const navigate = useNavigate()
    const location = useLocation()
    const { login } = useAuth()
    const routeState = location.state as MfaRouteState | null
    const ticket = routeState?.ticket ?? ''
    const mode = routeState?.mode
    const startRequested = useRef(false)

    const [setup, setSetup] = useState<AdminMfaEnrollmentStart | null>(null)
    const [enrollmentReady, setEnrollmentReady] = useState(false)
    const ready = mode === 'CHALLENGE' || enrollmentReady
    const [code, setCode] = useState('')
    const [loading, setLoading] = useState(false)
    const [error, setError] = useState('')
    const [recoveryCodes, setRecoveryCodes] = useState<string[] | null>(null)
    const [pendingEnrollmentAuth, setPendingEnrollmentAuth] = useState<AuthResponse | null>(null)
    const [recoveryCodeWarning, setRecoveryCodeWarning] = useState(false)
    const [recoveryCodesAcknowledged, setRecoveryCodesAcknowledged] = useState(false)
    const [copied, setCopied] = useState(false)

    useEffect(() => {
        if (!ticket || (mode !== 'ENROLLMENT' && mode !== 'CHALLENGE')) {
            navigate('/login', { replace: true, state: { message: 'Your administrator sign-in step expired. Please sign in again.' } })
            return
        }
        if (mode === 'CHALLENGE') return
        if (startRequested.current) return
        startRequested.current = true
        authService.startAdminMfaEnrollment({ ticket })
            .then(result => {
                setSetup(result)
                setEnrollmentReady(true)
            })
            .catch(() => {
                setError('Administrator enrollment could not be started. Your sign-in ticket may have expired; please sign in again.')
            })
    }, [ticket, mode, navigate])

    function messageFromError(problem: unknown) {
        if (axios.isAxiosError(problem)) {
            const body = problem.response?.data as { message?: string } | undefined
            return problem.code === 'ERR_NETWORK'
                ? 'Unable to connect. Please try again.'
                : body?.message || 'The verification could not be completed. Please try again.'
        }
        return 'Something went wrong. Please try again.'
    }

    async function submit(event: FormEvent<HTMLFormElement>) {
        event.preventDefault()
        setError('')
        const normalized = code.trim()
        if (mode === 'ENROLLMENT' && !/^\d{6}$/.test(normalized)) {
            setError('Enter the current six-digit code from your authenticator app.')
            return
        }
        if (mode === 'CHALLENGE'
            && !/^\d{6}$/.test(normalized)
            && !/^[a-fA-F0-9 -]{32,40}$/.test(normalized)) {
            setError('Enter a six-digit authenticator code or one of your 32-character recovery codes.')
            return
        }

        setLoading(true)
        try {
            const completion = mode === 'ENROLLMENT'
                ? await authService.confirmAdminMfaEnrollment({ ticket, code: normalized })
                : await authService.completeAdminMfaChallenge({ ticket, code: normalized })
            setCode('')
            if (mode === 'ENROLLMENT') {
                // Hold the bearer token in component memory until the one-time recovery codes are acknowledged.
                setPendingEnrollmentAuth(completion.auth)
                setRecoveryCodes(completion.recoveryCodes)
            } else {
                login(completion.auth)
                if (completion.recoveryCodeUsed) {
                    setRecoveryCodeWarning(true)
                } else {
                    navigate('/admin', { replace: true })
                }
            }
        } catch (problem) {
            setError(messageFromError(problem))
        } finally {
            setLoading(false)
        }
    }

    async function copyRecoveryCodes() {
        if (!recoveryCodes) return
        try {
            await navigator.clipboard.writeText(recoveryCodes.join('\n'))
            setCopied(true)
        } catch {
            setError('Clipboard access is unavailable. Copy the codes manually and store them securely.')
        }
    }

    if (recoveryCodeWarning) {
        return (
            <AuthShell variant="login" eyebrow="ADMINISTRATOR SECURITY" title="A recovery code was used."
                description="That code has been permanently consumed. After signing in, generate a fresh recovery-code set from the administrator security controls."
                footer={<p>Recovery codes should be stored separately from your authenticator device.</p>}>
                <div className="ss-security-note" role="status">
                    <ShieldCheck size={20} />
                    <span>Your sign-in is complete. The recovery code you entered cannot be used again.</span>
                </div>
                <button type="button" className="ss-primary-button" onClick={() => navigate('/admin/security', { replace: true })}>
                    Review administrator recovery codes <ArrowRight size={18} />
                </button>
            </AuthShell>
        )
    }

    if (recoveryCodes) {
        return (
            <AuthShell variant="login" eyebrow="ADMINISTRATOR SECURITY" title="Save your recovery codes."
                description="Your authenticator is now enrolled. Each recovery code can be used once if you lose access to your authenticator."
                footer={<p>Keep these codes private and store them somewhere secure.</p>}>
                {error && <div className="ss-alert ss-alert-error" role="alert">{error}</div>}
                <div className="ss-security-note" role="status">
                    <ShieldCheck size={20} />
                    <span>These codes are shown only once. ShopSphere stores only password hashes, not the original codes.</span>
                </div>
                <div className="ss-admin-mfa-recovery-codes" aria-label="One-time recovery codes">
                    {recoveryCodes.map(value => <code key={value}>{value}</code>)}
                </div>
                <button type="button" className="ss-primary-button" onClick={copyRecoveryCodes}>
                    <Copy size={17} /> {copied ? 'Copied recovery codes' : 'Copy all recovery codes'}
                </button>
                <label className="ss-check">
                    <input
                        type="checkbox"
                        checked={recoveryCodesAcknowledged}
                        onChange={event => setRecoveryCodesAcknowledged(event.target.checked)}
                    />
                    I have saved these recovery codes somewhere secure.
                </label>
                <button type="button" className="ss-primary-button" disabled={!recoveryCodesAcknowledged}
                    onClick={() => {
                        if (!pendingEnrollmentAuth) return
                        login(pendingEnrollmentAuth)
                        setPendingEnrollmentAuth(null)
                        navigate('/admin', { replace: true })
                    }}>
                    Continue to administrator dashboard <ArrowRight size={18} />
                </button>
            </AuthShell>
        )
    }

    return (
        <AuthShell variant="login"
            eyebrow="ADMINISTRATOR SECURITY"
            title={mode === 'ENROLLMENT' ? 'Secure your administrator account.' : 'Verify it’s really you.'}
            description={mode === 'ENROLLMENT'
                ? 'Add ShopSphere to an authenticator app, then enter the current six-digit code to finish setup.'
                : 'Enter the six-digit code from your authenticator app. You may use a recovery code instead.'}
            footer={<p>Need to restart? <Link to="/login">Return to sign in</Link></p>}>
            {error && <div className="ss-alert ss-alert-error" role="alert">{error}</div>}
            {mode === 'ENROLLMENT' && setup && (
                <div className="ss-form">
                    <div className="ss-security-note">
                        <ShieldCheck size={20} />
                        <span>Scan this QR code with your authenticator app, or enter the setup key manually.</span>
                    </div>
                    <div style={{ display: 'flex', justifyContent: 'center', padding: '12px' }}>
                        <img
                            src={`data:image/svg+xml;charset=utf-8,${encodeURIComponent(setup.qrCodeSvg)}`}
                            alt="ShopSphere administrator authenticator setup QR code"
                            width={240}
                            height={240}
                            style={{ background: '#fff', padding: '10px', borderRadius: '8px' }}
                        />
                    </div>
                    <label>Authenticator setup key
                        <span className="ss-input-wrap">
                            <input readOnly value={setup.secret} aria-label="Authenticator setup key" />
                        </span>
                    </label>
                    <details>
                        <summary>Show manual setup URI</summary>
                        <p className="ss-small-note" style={{ overflowWrap: 'anywhere' }}>{setup.otpauthUri}</p>
                    </details>
                    <p className="ss-small-note">The setup key is displayed only during this enrollment step. Do not share it.</p>
                </div>
            )}
            {mode === 'CHALLENGE' && (
                <div className="ss-security-note">
                    <ShieldCheck size={20} />
                    <span>Authenticator codes refresh every 30 seconds. A recovery code is single-use.</span>
                </div>
            )}
            {ready && (
                <form className="ss-form" onSubmit={submit}>
                    <label>{mode === 'ENROLLMENT' ? 'Six-digit authenticator code' : 'Authenticator or recovery code'}
                        <span className="ss-input-wrap">
                            <input
                                inputMode="text"
                                autoComplete="one-time-code"
                                required
                                maxLength={64}
                                value={code}
                                onChange={event => setCode(event.target.value.slice(0, 64))}
                                placeholder={mode === 'ENROLLMENT' ? '000000' : 'Enter your code'}
                            />
                        </span>
                    </label>
                    <button className="ss-primary-button" disabled={loading}>
                        {loading ? <LoaderCircle className="ss-spin" size={18} /> : <>Verify and continue <ArrowRight size={18} /></>}
                    </button>
                </form>
            )}
            {!ready && !error && (
                <div className="ss-small-note" role="status"><LoaderCircle className="ss-spin" size={18} /> Preparing secure enrollment.</div>
            )}
        </AuthShell>
    )
}
