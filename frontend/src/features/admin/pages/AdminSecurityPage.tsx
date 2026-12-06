import { useState } from 'react'
import { Copy, KeyRound, LoaderCircle, ShieldCheck, RefreshCw } from 'lucide-react'
import { authService } from '../../auth/services/authService'
import { useAuth } from '../../auth/AuthContext'
import type { AdminMfaCompletion, AdminMfaEnrollmentStart } from '../../auth/types/auth'

export default function AdminSecurityPage() {
    const { login } = useAuth()
    const [recoveryCodes, setRecoveryCodes] = useState<string[] | null>(null)
    const [acknowledged, setAcknowledged] = useState(false)
    const [copied, setCopied] = useState(false)
    const [loading, setLoading] = useState(false)
    const [error, setError] = useState('')
    const [message, setMessage] = useState('')

    const [currentCode, setCurrentCode] = useState('')
    const [replacementTicket, setReplacementTicket] = useState('')
    const [replacementSetup, setReplacementSetup] = useState<AdminMfaEnrollmentStart | null>(null)
    const [replacementCode, setReplacementCode] = useState('')
    const [replacementCompletion, setReplacementCompletion] = useState<AdminMfaCompletion | null>(null)
    const [replacementAcknowledged, setReplacementAcknowledged] = useState(false)
    const [replacementCopied, setReplacementCopied] = useState(false)

    async function regenerate() {
        setError('')
        setMessage('')
        if (!window.confirm('Regenerate administrator recovery codes? All previously issued recovery codes will become invalid immediately.')) {
            return
        }
        setLoading(true)
        try {
            const result = await authService.regenerateAdminRecoveryCodes()
            setRecoveryCodes(result.recoveryCodes)
            setAcknowledged(false)
            setCopied(false)
            setMessage('A new recovery-code set was created. The previous set has been invalidated.')
        } catch {
            setError('Recovery codes could not be regenerated. Your administrator session may have expired; sign in again and retry.')
        } finally {
            setLoading(false)
        }
    }

    async function copyCodes() {
        if (!recoveryCodes) return
        try {
            await navigator.clipboard.writeText(recoveryCodes.join('\\n'))
            setCopied(true)
            setError('')
        } catch {
            setError('Clipboard access is unavailable. Copy the codes manually and store them securely.')
        }
    }

    async function copyReplacementCodes() {
        if (!replacementCompletion) return
        try {
            await navigator.clipboard.writeText(replacementCompletion.recoveryCodes.join('\\n'))
            setReplacementCopied(true)
            setError('')
        } catch {
            setError('Clipboard access is unavailable. Copy the replacement recovery codes manually and store them securely.')
        }
    }

    async function beginReplacement() {
        setError('')
        setMessage('')
        if (!/^\\d{6}$/.test(currentCode.trim())) {
            setError('Enter the current six-digit code from your existing authenticator.')
            return
        }
        if (!window.confirm('Start replacing your administrator authenticator? The current authenticator will remain valid until the new one is confirmed.')) {
            return
        }
        setLoading(true)
        try {
            const ticket = await authService.beginAdminAuthenticatorReplacement({ currentCode: currentCode.trim() })
            setReplacementTicket(ticket.ticket)
            const setup = await authService.startAdminAuthenticatorReplacement({ ticket: ticket.ticket })
            setReplacementSetup(setup)
            setCurrentCode('')
            setMessage('Scan the new QR code and verify it. Your existing authenticator remains active until confirmation succeeds.')
        } catch {
            setError('Authenticator replacement could not be started. Verify your current code and administrator session, then retry.')
            setReplacementTicket('')
            setReplacementSetup(null)
        } finally {
            setLoading(false)
        }
    }

    async function confirmReplacement() {
        setError('')
        if (!replacementTicket || !/^\\d{6}$/.test(replacementCode.trim())) {
            setError('Enter the six-digit code from the new authenticator.')
            return
        }
        setLoading(true)
        try {
            const result = await authService.confirmAdminAuthenticatorReplacement({
                ticket: replacementTicket,
                code: replacementCode.trim(),
            })
            setReplacementCompletion(result)
            setReplacementCode('')
            setReplacementSetup(null)
            setReplacementTicket('')
            setReplacementAcknowledged(false)
            setMessage('Authenticator replaced. All previous recovery codes have also been invalidated.')
        } catch {
            setError('The new authenticator code was not accepted. Check the code and try again before the replacement ticket expires.')
        } finally {
            setLoading(false)
        }
    }

    return (
        <section>
            <div className="admin-page-head">
                <div>
                    <div className="admin-kicker">ACCOUNT PROTECTION</div>
                    <h1 className="admin-page-title">Administrator security</h1>
                    <p className="admin-page-subtitle">Manage your authenticator and one-time recovery codes.</p>
                </div>
            </div>

            {error && <div className="ss-alert ss-alert-error" role="alert">{error}</div>}
            {message && <div className="ss-alert ss-alert-success" role="status">{message}</div>}

            <div className="admin-panel">
                <div className="admin-panel-body" style={{ padding: 28 }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 12, marginBottom: 18 }}>
                        <RefreshCw size={25} />
                        <div>
                            <strong style={{ display: 'block' }}>Replace authenticator</strong>
                            <span className="admin-page-subtitle">Confirm your current authenticator before enrolling a replacement.</span>
                        </div>
                    </div>

                    {replacementCompletion ? (
                        <div className="ss-form" style={{ marginTop: 18 }}>
                            <div className="ss-security-note" role="status">
                                <ShieldCheck size={20} />
                                <span>Your new authenticator is active. The old authenticator and all previous recovery codes are invalid. Save this new recovery-code set now.</span>
                            </div>
                            <div className="ss-admin-mfa-recovery-codes" aria-label="New recovery codes after authenticator replacement">
                                {replacementCompletion.recoveryCodes.map(value => <code key={value}>{value}</code>)}
                            </div>
                            <button type="button" className="ss-primary-button" onClick={copyReplacementCodes}>
                                <Copy size={17} /> {replacementCopied ? 'Copied recovery codes' : 'Copy new recovery codes'}
                            </button>
                            <label className="ss-check">
                                <input type="checkbox" checked={replacementAcknowledged}
                                    onChange={event => setReplacementAcknowledged(event.target.checked)} />
                                I have saved the new recovery codes somewhere secure.
                            </label>
                            <button type="button" className="ss-primary-button" disabled={!replacementAcknowledged}
                                onClick={() => {
                                    login(replacementCompletion.auth)
                                    setReplacementCompletion(null)
                                    setReplacementCopied(false)
                                    setMessage('Authenticator replacement completed. Your administrator session has been refreshed.')
                                }}>
                                Finish authenticator replacement
                            </button>
                        </div>
                    ) : replacementSetup ? (
                        <div className="ss-form" style={{ marginTop: 18 }}>
                            <div className="ss-security-note">
                                <ShieldCheck size={20} />
                                <span>Scan this QR code using your new authenticator. Your old authenticator remains active until you confirm the new code.</span>
                            </div>
                            <div style={{ display: 'flex', justifyContent: 'center', padding: 12 }}>
                                <img
                                    src={`data:image/svg+xml;charset=utf-8,${encodeURIComponent(replacementSetup.qrCodeSvg)}`}
                                    alt="Replacement administrator authenticator QR code"
                                    width={240}
                                    height={240}
                                    style={{ background: '#fff', padding: 10, borderRadius: 8 }}
                                />
                            </div>
                            <label>New authenticator setup key
                                <span className="ss-input-wrap">
                                    <input readOnly value={replacementSetup.secret} aria-label="New authenticator setup key" />
                                </span>
                            </label>
                            <details>
                                <summary>Show manual setup URI</summary>
                                <p className="ss-small-note" style={{ overflowWrap: 'anywhere' }}>{replacementSetup.otpauthUri}</p>
                            </details>
                            <label>Code from your new authenticator
                                <span className="ss-input-wrap">
                                    <input inputMode="numeric" autoComplete="one-time-code" maxLength={6}
                                        value={replacementCode} onChange={event => setReplacementCode(event.target.value.replace(/\\D/g, '').slice(0, 6))}
                                        placeholder="000000" />
                                </span>
                            </label>
                            <button type="button" className="ss-primary-button" onClick={confirmReplacement} disabled={loading || replacementCode.length !== 6}>
                                {loading ? <LoaderCircle className="ss-spin" size={18} /> : 'Confirm new authenticator'}
                            </button>
                            <p className="ss-small-note">This setup expires in about {Math.ceil(replacementSetup.expiresInSeconds / 60)} minutes. Closing this page does not disable the existing authenticator.</p>
                        </div>
                    ) : (
                        <div className="ss-form" style={{ marginTop: 18 }}>
                            <p className="admin-page-subtitle">
                                You must prove possession of the currently enrolled authenticator. A recovery code cannot authorize replacement.
                                The old authenticator stays active until the new one is successfully confirmed.
                            </p>
                            <label>Current six-digit authenticator code
                                <span className="ss-input-wrap">
                                    <input inputMode="numeric" autoComplete="one-time-code" maxLength={6}
                                        value={currentCode} onChange={event => setCurrentCode(event.target.value.replace(/\\D/g, '').slice(0, 6))}
                                        placeholder="000000" />
                                </span>
                            </label>
                            <button type="button" className="ss-primary-button" onClick={beginReplacement}
                                disabled={loading || currentCode.length !== 6}>
                                {loading ? <LoaderCircle className="ss-spin" size={18} /> : <><RefreshCw size={18} /> Start authenticator replacement</>}
                            </button>
                        </div>
                    )}
                </div>
            </div>

            <div className="admin-panel" style={{ marginTop: 18 }}>
                <div className="admin-panel-body" style={{ padding: 28 }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 12, marginBottom: 18 }}>
                        <ShieldCheck size={25} />
                        <div>
                            <strong style={{ display: 'block' }}>Authenticator recovery</strong>
                            <span className="admin-page-subtitle">Recovery codes are single-use alternatives to your TOTP authenticator.</span>
                        </div>
                    </div>
                    <p className="admin-page-subtitle">
                        Regenerate codes if you have used one, suspect a code was exposed, or need a new set.
                        This action invalidates every unused code from the previous set. Your authenticator remains enrolled.
                    </p>
                    {!recoveryCodes ? (
                        <button type="button" className="ss-primary-button" onClick={regenerate} disabled={loading}>
                            {loading ? <LoaderCircle className="ss-spin" size={18} /> : <><KeyRound size={18} /> Regenerate recovery codes</>}
                        </button>
                    ) : (
                        <div className="ss-form" style={{ marginTop: 22 }}>
                            <div className="ss-security-note" role="status">
                                <ShieldCheck size={20} />
                                <span>These codes are shown only now. ShopSphere stores only password hashes. Copy or save them before leaving this page.</span>
                            </div>
                            <div className="ss-admin-mfa-recovery-codes" aria-label="New one-time administrator recovery codes">
                                {recoveryCodes.map(value => <code key={value}>{value}</code>)}
                            </div>
                            <button type="button" className="ss-primary-button" onClick={copyCodes}>
                                <Copy size={17} /> {copied ? 'Copied recovery codes' : 'Copy all recovery codes'}
                            </button>
                            <label className="ss-check">
                                <input type="checkbox" checked={acknowledged}
                                    onChange={event => setAcknowledged(event.target.checked)} />
                                I have saved this new recovery-code set somewhere secure.
                            </label>
                            <button type="button" className="ss-primary-button" disabled={!acknowledged}
                                onClick={() => { setRecoveryCodes(null); setMessage('Recovery-code replacement acknowledged. Keep the new codes private.') }}>
                                Done
                            </button>
                        </div>
                    )}
                </div>
            </div>

            <div className="admin-panel" style={{ marginTop: 18 }}>
                <div className="admin-panel-body" style={{ padding: 24 }}>
                    <strong>Important recovery policy</strong>
                    <p className="admin-page-subtitle">
                        Do not share authenticator secrets or recovery codes. Email-only password recovery does not reset or disable administrator MFA.
                        Authenticator replacement requires the current TOTP factor. Operator-assisted dual-control recovery is a separate controlled process.
                    </p>
                </div>
            </div>
        </section>
    )
}
