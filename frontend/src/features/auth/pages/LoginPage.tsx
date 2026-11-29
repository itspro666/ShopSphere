import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import axios from 'axios'
import { ArrowRight, Eye, EyeOff, LockKeyhole, Mail, LoaderCircle } from 'lucide-react'
import AuthShell from '../components/AuthShell'
import SocialLoginButtons from '../components/SocialLoginButtons'
import { authService } from '../services/authService'
import { useAuth } from '../AuthContext'

interface ApiError { message?: string }

export default function LoginPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const { login, logout } = useAuth()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [visible, setVisible] = useState(false)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const successMessage = typeof location.state?.message === 'string' ? location.state.message : ''
  const oauthError = new URLSearchParams(location.search).get('oauth_error') === '1'
  const from = location.state?.from
  const requestedDestination = typeof from?.pathname === 'string' && from.pathname.startsWith('/') ? from.pathname : null

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    setLoading(true)
    try {
      const result = await authService.login({ email: email.trim(), password })
      if (result.status === 'AUTHENTICATED' && result.auth) {
        login(result.auth)
        // Respect a protected route the user originally requested.
        const destination = requestedDestination ?? (result.auth.role === 'ADMIN' ? '/admin' : '/')
        navigate(destination, { replace: true })
        return
      }
      if (result.mfaTicket && (result.status === 'ADMIN_MFA_REQUIRED'
          || result.status === 'ADMIN_MFA_ENROLLMENT_REQUIRED')) {
        // Remove any previous account's bearer token before sending the ticket-only MFA calls.
        logout()
        navigate('/admin-mfa', {
          replace: true,
          state: {
            ticket: result.mfaTicket,
            mode: result.status === 'ADMIN_MFA_ENROLLMENT_REQUIRED' ? 'ENROLLMENT' : 'CHALLENGE',
          },
        })
        return
      }
      throw new Error('The sign-in response was incomplete.')
    } catch (err) {
      if (axios.isAxiosError(err)) {
        const data = err.response?.data as ApiError | undefined
        setError(err.code === 'ERR_NETWORK' ? 'Unable to connect. Please try again.' : data?.message || 'Email or password is incorrect.')
      } else setError('Something went wrong. Please try again.')
    } finally { setLoading(false) }
  }

  return (
    <AuthShell variant="login" eyebrow="WELCOME BACK" title="Good to see you again." description="Sign in to continue your ShopSphere journey." footer={
      <p>New to ShopSphere? <Link to="/register">Create an account</Link></p>
    }>
      {successMessage && <div className="ss-alert ss-alert-success" role="status">{successMessage}</div>}
      {oauthError && <div className="ss-alert ss-alert-error" role="alert">Social sign-in could not be completed. Please try again or use your email and password.</div>}
      {error && <div className="ss-alert ss-alert-error" role="alert">{error}</div>}
      <form className="ss-form" onSubmit={submit}>
        <label>Email address
          <span className="ss-input-wrap"><Mail size={18} /><input type="email" required maxLength={190} autoComplete="email" value={email} onChange={e => setEmail(e.target.value)} placeholder="you@example.com" /></span>
        </label>
        <label>Password
          <span className="ss-input-wrap"><LockKeyhole size={18} /><input type={visible ? 'text' : 'password'} required maxLength={128} autoComplete="current-password" value={password} onChange={e => setPassword(e.target.value)} placeholder="Enter your password" /><button type="button" className="ss-icon-button" aria-label={visible ? 'Hide password' : 'Show password'} onClick={() => setVisible(v => !v)}>{visible ? <EyeOff size={18} /> : <Eye size={18} />}</button></span>
        </label>
        <div className="ss-form-meta">
          <span />
          <Link to="/forgot-password">Forgot password?</Link>
        </div>
        <button className="ss-primary-button" disabled={loading}>{loading ? <LoaderCircle className="ss-spin" size={18} /> : <>Sign in <ArrowRight size={18} /></>}</button>
      </form>
      <SocialLoginButtons />
      <p className="ss-small-note">Secure sign-in with your registered email and password.</p>
    </AuthShell>
  )
}
