import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import axios from 'axios'
import { ArrowLeft, ArrowRight, Eye, EyeOff, KeyRound, LockKeyhole, Mail, LoaderCircle, ShieldCheck } from 'lucide-react'
import AuthShell from '../components/AuthShell'
import { authService } from '../services/authService'

interface ApiError { message?: string }
const passwordPattern = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9\s])\S+$/

export default function ForgotPasswordPage() {
  const navigate = useNavigate()
  const [step, setStep] = useState<'request' | 'reset'>('request')
  const [email, setEmail] = useState('')
  const [otp, setOtp] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [visible, setVisible] = useState(false)
  const [visibleConfirm, setVisibleConfirm] = useState(false)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')

  function errorText(err: unknown) {
    if (axios.isAxiosError(err)) {
      const data = err.response?.data as ApiError | undefined
      return err.code === 'ERR_NETWORK' ? 'Unable to connect. Please try again.' : data?.message || 'Request failed. Please try again.'
    }
    return 'Something went wrong. Please try again.'
  }

  async function requestOtp(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setError(''); setMessage(''); setLoading(true)
    try {
      const result = await authService.requestPasswordReset({ email: email.trim() })
      setStep('reset')
      setMessage(result.message || 'If the account exists, a password-reset code has been sent.')
    } catch (err) { setError(errorText(err)) } finally { setLoading(false) }
  }

  async function resetPassword(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setError(''); setMessage('')
    if (!/^\d{6}$/.test(otp)) return setError('Enter the six-digit verification code.')
    if (newPassword.length < 8 || newPassword.length > 128 || !passwordPattern.test(newPassword)) {
      return setError('Use 8–128 characters with uppercase, lowercase, a number and a special character. No spaces.')
    }
    if (newPassword !== confirmPassword) return setError('Your passwords do not match.')
    setLoading(true)
    try {
      await authService.resetPassword({ email: email.trim(), otp, newPassword })
      navigate('/login', { replace: true, state: { message: 'Password reset successfully. Sign in with your new password.' } })
    } catch (err) { setError(errorText(err)) } finally { setLoading(false) }
  }

  return (
    <AuthShell variant="recovery" eyebrow="ACCOUNT RECOVERY" title={step === 'request' ? 'Let’s get you back in.' : 'A new chapter starts here.'} description={step === 'request' ? 'Enter your registered email. We’ll send a one-time code to verify it’s you.' : 'Verify the one-time code and choose a new password for your account.'} footer={
      <p>Remember your password? <Link to="/login">Back to sign in</Link></p>
    }>
      <div className="ss-progress"><div className="ss-progress-label"><span>RECOVERY</span><span>STEP {step === 'request' ? '01' : '02'} / 02</span></div><div className="ss-progress-track"><span className={step === 'reset' ? 'is-complete' : ''} /></div></div>
      {error && <div className="ss-alert ss-alert-error" role="alert">{error}</div>}
      {message && <div className="ss-alert ss-alert-success" role="status">{message}</div>}
      {step === 'request' ? (
        <form className="ss-form" onSubmit={requestOtp}>
          <label>Registered email address<span className="ss-input-wrap"><Mail size={18} /><input type="email" required maxLength={190} autoComplete="email" value={email} onChange={e => setEmail(e.target.value)} placeholder="you@example.com" /></span></label>
          <div className="ss-security-note"><ShieldCheck size={19} /><span>Your password-reset code is separate from your email-verification code and can only be used once.</span></div>
          <button className="ss-primary-button" disabled={loading}>{loading ? <LoaderCircle className="ss-spin" size={18} /> : <>Send verification code <ArrowRight size={18} /></>}</button>
        </form>
      ) : (
        <form className="ss-form" onSubmit={resetPassword}>
          <div className="ss-email-chip"><Mail size={18} /><span><small>CODE SENT TO</small><strong>{email}</strong></span></div>
          <label>Six-digit verification code<span className="ss-input-wrap"><KeyRound size={18} /><input inputMode="numeric" autoComplete="one-time-code" required maxLength={6} pattern="\d{6}" value={otp} onChange={e => setOtp(e.target.value.replace(/\D/g, '').slice(0, 6))} placeholder="000000" /></span></label>
          <label>New password<span className="ss-input-wrap"><LockKeyhole size={18} /><input type={visible ? 'text' : 'password'} required minLength={8} maxLength={128} autoComplete="new-password" value={newPassword} onChange={e => setNewPassword(e.target.value)} placeholder="Create a strong password" /><button type="button" className="ss-icon-button" onClick={() => setVisible(v => !v)} aria-label={visible ? 'Hide password' : 'Show password'}>{visible ? <EyeOff size={18} /> : <Eye size={18} />}</button></span></label>
          <label>Confirm new password<span className="ss-input-wrap"><LockKeyhole size={18} /><input type={visibleConfirm ? 'text' : 'password'} required autoComplete="new-password" value={confirmPassword} onChange={e => setConfirmPassword(e.target.value)} placeholder="Re-enter new password" /><button type="button" className="ss-icon-button" onClick={() => setVisibleConfirm(v => !v)} aria-label={visibleConfirm ? 'Hide password' : 'Show password'}>{visibleConfirm ? <EyeOff size={18} /> : <Eye size={18} />}</button></span></label>
          <p className="ss-password-hint">8–128 characters · uppercase · lowercase · number · special character · no spaces</p>
          <button className="ss-primary-button" disabled={loading}>{loading ? <LoaderCircle className="ss-spin" size={18} /> : <>Reset password <ArrowRight size={18} /></>}</button>
          <button type="button" className="ss-back-button" onClick={() => { setStep('request'); setOtp(''); setNewPassword(''); setConfirmPassword(''); setError(''); setMessage('') }}><ArrowLeft size={15} /> Change email address</button>
        </form>
      )}
    </AuthShell>
  )
}
