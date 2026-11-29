import { useState } from 'react'
import { Copy, KeyRound, LoaderCircle, ShieldCheck } from 'lucide-react'
import { authService } from '../../auth/services/authService'

export default function AdminSecurityPage() {
    const [recoveryCodes, setRecoveryCodes] = useState<string[] | null>(null)
    const [acknowledged, setAcknowledged] = useState(false)
    const [copied, setCopied] = useState(false)
    const [loading, setLoading] = useState(false)
    const [error, setError] = useState('')
    const [message, setMessage] = useState('')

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
        } catch (problem) {
            setError('Recovery codes could not be regenerated. Your administrator session may have expired; sign in again and retry.')
        } finally {
            setLoading(false)
        }
    }

    async function copyCodes() {
        if (!recoveryCodes) return
        try {
            await navigator.clipboard.writeText(recoveryCodes.join('\n'))
            setCopied(true)
            setError('')
        } catch {
            setError('Clipboard access is unavailable. Copy the codes manually and store them securely.')
        }
    }

    return (
        <section>
            <div className="admin-page-head">
                <div>
                    <div className="admin-kicker">ACCOUNT PROTECTION</div>
                    <h1 className="admin-page-title">Administrator security</h1>
                    <p className="admin-page-subtitle">Manage the one-time recovery codes for your authenticator-protected administrator account.</p>
                </div>
            </div>

            {error && <div className="ss-alert ss-alert-error" role="alert">{error}</div>}
            {message && <div className="ss-alert ss-alert-success" role="status">{message}</div>}

            <div className="admin-panel">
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
                        Authenticator replacement and operator-assisted recovery require a controlled process and are not self-service in this release.
                    </p>
                </div>
            </div>
        </section>
    )
}
