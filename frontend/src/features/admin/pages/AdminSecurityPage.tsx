import { useState } from 'react'
import { Copy, KeyRound, LoaderCircle, ShieldCheck, RefreshCw } from 'lucide-react'
import { authService } from '../../auth/services/authService'
import { useAuth } from '../../auth/AuthContext'
import type { AdminMfaCompletion, AdminMfaEnrollmentStart, AdminMfaOperatorRecoveryView } from '../../auth/types/auth'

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
    const [operatorTargetId, setOperatorTargetId] = useState('')
    const [operatorCase, setOperatorCase] = useState('')
    const [operatorReason, setOperatorReason] = useState('')
    const [operatorCurrentCode, setOperatorCurrentCode] = useState('')
    const [operatorRequests, setOperatorRequests] = useState<AdminMfaOperatorRecoveryView[]>([])
    const [approvalCodes, setApprovalCodes] = useState<Record<string, string>>({})
    const [operatorBusy, setOperatorBusy] = useState(false)

    async function refreshOperatorRequests() {
        setOperatorBusy(true); setError('')
        try { setOperatorRequests(await authService.listAdminOperatorRecoveryRequests()) }
        catch { setError('Pending dual-control recovery requests could not be loaded.') }
        finally { setOperatorBusy(false) }
    }

    async function submitOperatorRecoveryRequest() {
        setError('')
        if (!operatorTargetId.trim() || !operatorCase.trim() || operatorReason.trim().length < 20 || !/^\\d{6}$/.test(operatorCurrentCode)) {
            setError('Enter target admin user ID, case reference, reason (at least 20 characters), and your fresh six-digit authenticator code.')
            return
        }
        if (!window.confirm('Create a 24-hour dual-control request? A different MFA-authenticated administrator must approve it. MFA is not reset yet.')) return
        setOperatorBusy(true)
        try {
            await authService.createAdminOperatorRecoveryRequest({
                targetUserId: operatorTargetId.trim(), caseReference: operatorCase.trim(),
                reason: operatorReason.trim(), currentCode: operatorCurrentCode,
            })
            setOperatorTargetId(''); setOperatorCase(''); setOperatorReason(''); setOperatorCurrentCode('')
            setMessage('Request created. A different eligible administrator must approve with their own fresh authenticator code.')
            setOperatorRequests(await authService.listAdminOperatorRecoveryRequests())
        } catch { setError('Request failed. Check target eligibility, current TOTP, and existing pending requests.') }
        finally { setOperatorBusy(false) }
    }

    async function approveOperatorRecovery(id: string) {
        const code = approvalCodes[id] || ''
        if (!/^\\d{6}$/.test(code)) { setError('Enter your fresh six-digit authenticator code.'); return }
        if (!window.confirm('IRREVERSIBLE MFA RESET: revoke target sessions, delete recovery codes, disable the old factor, and require new MFA enrollment?')) return
        setOperatorBusy(true); setError('')
        try {
            await authService.approveAdminOperatorRecoveryRequest(id, { currentCode: code })
            setApprovalCodes(current => ({ ...current, [id]: '' }))
            setMessage('Recovery approved. Target sessions and recovery codes were revoked; fresh MFA enrollment is required.')
            setOperatorRequests(await authService.listAdminOperatorRecoveryRequests())
        } catch { setError('Approval failed. The requester and target cannot approve; use a different eligible administrator and fresh TOTP.') }
        finally { setOperatorBusy(false) }
    }

    async function cancelOperatorRecovery(id: string) {
        setOperatorBusy(true); setError('')
        try {
            await authService.cancelAdminOperatorRecoveryRequest(id)
            setOperatorRequests(await authService.listAdminOperatorRecoveryRequests())
            setMessage('Recovery request cancelled.')
        } catch { setError('Only the requester can cancel a pending recovery request.') }
        finally { setOperatorBusy(false) }
    }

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

            <div className="admin-panel" style={{ marginTop: 18 }}>
                <div className="admin-panel-body" style={{ padding: 28 }}>
                    <strong>Operator-assisted MFA recovery — dual control</strong>
                    <p className="admin-page-subtitle">For an administrator who has lost both their authenticator and all recovery codes. Two different eligible administrators must participate.</p>
                    <div className="ss-security-note">
                        <ShieldCheck size={20} />
                        <span>Both operators need a completed MFA session and a fresh, non-replayed TOTP code. The requester and target cannot approve. Approval clears the target's old MFA factor, deletes all recovery codes, revokes all sessions, and forces enrollment at next sign-in. Requests expire after 24 hours.</span>
                    </div>
                    <div className="ss-form" style={{ marginTop: 16 }}>
                        <label>Target administrator user ID<span className="ss-input-wrap"><input value={operatorTargetId} onChange={e => setOperatorTargetId(e.target.value)} maxLength={36} /></span></label>
                        <label>Incident / support case reference<span className="ss-input-wrap"><input value={operatorCase} onChange={e => setOperatorCase(e.target.value)} maxLength={64} /></span></label>
                        <label>Reason and evidence summary (20–500 characters)<span className="ss-input-wrap"><textarea value={operatorReason} onChange={e => setOperatorReason(e.target.value)} minLength={20} maxLength={500} rows={3} /></span></label>
                        <label>Your fresh authenticator code<span className="ss-input-wrap"><input inputMode="numeric" maxLength={6} value={operatorCurrentCode} onChange={e => setOperatorCurrentCode(e.target.value.replace(/\\D/g, '').slice(0, 6))} placeholder="000000" /></span></label>
                        <button type="button" className="ss-primary-button" disabled={operatorBusy || operatorCurrentCode.length !== 6} onClick={submitOperatorRecoveryRequest}>Create dual-control request</button>
                        <button type="button" className="ss-primary-button" disabled={operatorBusy} onClick={refreshOperatorRequests}>Refresh pending requests</button>
                    </div>
                    {operatorRequests.map(request => <div key={request.id} className="ss-security-note" style={{ display: 'block', marginTop: 14 }}>
                        <strong>{request.caseReference} · {request.status}</strong>
                        <p>Target: {request.targetUserId}<br />Requester: {request.requesterUserId}<br />Expires: {new Date(request.expiresAt).toLocaleString()}</p>
                        <p>{request.reason}</p>
                        <label>Approver's fresh authenticator code<span className="ss-input-wrap"><input inputMode="numeric" maxLength={6} value={approvalCodes[request.id] || ''} onChange={e => setApprovalCodes(current => ({ ...current, [request.id]: e.target.value.replace(/\\D/g, '').slice(0, 6) }))} placeholder="000000" /></span></label>
                        <button type="button" className="ss-primary-button" disabled={operatorBusy || (approvalCodes[request.id] || '').length !== 6} onClick={() => approveOperatorRecovery(request.id)}>Approve and reset target MFA</button>
                        <button type="button" className="ss-primary-button" disabled={operatorBusy} onClick={() => cancelOperatorRecovery(request.id)}>Cancel request (requester only)</button>
                    </div>)}
                    <p className="ss-small-note">Verify identity through the organization's independent incident process. A case reference alone is not identity proof. The requester and target account are technically prohibited from approving.</p>
                </div>
            </div>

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
                        Authenticator replacement requires the current TOTP factor. Operator-assisted recovery requires two distinct MFA-authenticated administrators and fresh TOTP proof from both.
                    </p>
                </div>
            </div>
        </section>
    )
}
