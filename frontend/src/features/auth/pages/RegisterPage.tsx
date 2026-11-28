import { useRef, useState } from 'react'
import type { FormEvent, KeyboardEvent, ClipboardEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import axios from 'axios'
import {
  ArrowLeft,
  ArrowRight,
  Check,
  Eye,
  EyeOff,
  LoaderCircle,
  LockKeyhole,
  Mail,
  Phone,
  ShieldCheck,
  UserRound,
  Clock,
  Search,
} from 'lucide-react'

import '../register-design.css'
import AuthShell from '../components/AuthShell'
import SocialLoginButtons from '../components/SocialLoginButtons'
import { authService } from '../services/authService'
import { useAuth } from '../AuthContext'

interface ApiError {
  message?: string
}

const passwordPattern =
    /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9\s])\S+$/

export default function RegisterPage() {
  const navigate = useNavigate()
  const { login } = useAuth()

  const [step, setStep] = useState<'register' | 'verify'>('register')

  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [phone, setPhone] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [otp, setOtp] = useState('')

  const otpRefs = useRef<(HTMLInputElement | null)[]>([])

  const [visible, setVisible] = useState(false)
  const [visibleConfirm, setVisibleConfirm] = useState(false)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')

  function errorText(err: unknown) {
    if (axios.isAxiosError(err)) {
      const data = err.response?.data as ApiError | undefined

      return err.code === 'ERR_NETWORK'
          ? 'Unable to connect. Please try again.'
          : data?.message || 'Registration could not be completed.'
    }

    return 'Something went wrong. Please try again.'
  }

  // --------------------------------------------------
  // REGISTRATION
  // --------------------------------------------------

  async function register(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()

    setError('')
    setMessage('')

    if (
        password.length < 8 ||
        password.length > 128 ||
        !passwordPattern.test(password)
    ) {
      setError(
          'Password must be 8–128 characters with uppercase, lowercase, number and special character. No spaces.'
      )
      return
    }

    if (password !== confirmPassword) {
      setError('Your passwords do not match.')
      return
    }

    setLoading(true)

    try {
      const result = await authService.register({
        name: name.trim(),
        email: email.trim(),
        password,
        phone: phone.trim() || undefined,
      })

      setOtp('')
      setStep('verify')

      setMessage(
          result.message ||
          'Your verification request was received. Check your email for the verification code.'
      )

      // Focus the first OTP box after the verification screen renders.
      window.setTimeout(() => {
        otpRefs.current[0]?.focus()
      }, 100)
    } catch (err) {
      setError(errorText(err))
    } finally {
      setLoading(false)
    }
  }

  // --------------------------------------------------
  // OTP INPUT HANDLING
  // --------------------------------------------------

  function updateOtp(index: number, value: string) {
    const digits = value.replace(/\D/g, '')

    if (!digits) {
      const next = otp.padEnd(6, ' ').split('')
      next[index] = ''
      setOtp(next.join('').trimEnd())
      return
    }

    const next = otp.padEnd(6, ' ').split('')

    if (digits.length > 1) {
      const pasted = digits.slice(0, 6)

      setOtp(pasted)

      otpRefs.current[Math.min(pasted.length, 5)]?.focus()
      return
    }

    next[index] = digits[0]

    setOtp(next.join('').trimEnd())

    if (index < 5) {
      otpRefs.current[index + 1]?.focus()
    }
  }

  function handleOtpPaste(
      event: ClipboardEvent<HTMLInputElement>
  ) {
    event.preventDefault()

    const digits = event.clipboardData
        .getData('text')
        .replace(/\D/g, '')
        .slice(0, 6)

    if (!digits) return

    setOtp(digits)

    otpRefs.current[Math.min(digits.length, 5)]?.focus()
  }

  function handleOtpKeyDown(
      index: number,
      event: KeyboardEvent<HTMLInputElement>
  ) {
    if (
        event.key === 'Backspace' &&
        !otp[index] &&
        index > 0
    ) {
      otpRefs.current[index - 1]?.focus()
    }

    if (event.key === 'ArrowLeft' && index > 0) {
      otpRefs.current[index - 1]?.focus()
    }

    if (event.key === 'ArrowRight' && index < 5) {
      otpRefs.current[index + 1]?.focus()
    }
  }

  // --------------------------------------------------
  // EMAIL VERIFICATION
  // --------------------------------------------------

  async function verify(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()

    setError('')
    setMessage('')

    if (!/^\d{6}$/.test(otp)) {
      setError('Enter the six-digit verification code.')
      return
    }

    setLoading(true)

    try {
      const result = await authService.verifyEmail({
        email: email.trim(),
        otp,
      })

      login(result)

      navigate('/', { replace: true })
    } catch (err) {
      setError(errorText(err))
    } finally {
      setLoading(false)
    }
  }

  // --------------------------------------------------
  // RETURN TO REGISTRATION
  // --------------------------------------------------

  function backToRegistration() {
    setStep('register')
    setOtp('')
    setError('')
    setMessage('')
  }

  // --------------------------------------------------
  // UI
  // --------------------------------------------------

  return (
      <AuthShell
          variant="register"
          verification={step === 'verify'}
          eyebrow={
            step === 'register'
                ? 'JOIN THE SHOPSPHERE FAMILY'
                : 'EMAIL VERIFICATION'
          }
          title={
            step === 'register'
                ? 'Create your account.'
                : 'Verify your email'
          }
          description={
            step === 'register'
                ? 'Create your personal account and make room for better discoveries.'
                : ''
          }
          footer={
            <p>
              Already part of ShopSphere?{' '}
              <Link to="/login">Sign in</Link>
            </p>
          }
      >
        {error && (
            <div className="ss-alert ss-alert-error" role="alert">
              {error}
            </div>
        )}

        {message && (
            <div className="ss-alert ss-alert-success" role="status">
              {message}
            </div>
        )}

        {/* ============================================= */}
        {/* REGISTRATION FORM                             */}
        {/* ============================================= */}

        {step === 'register' ? (
            <>
              <form
                  className="ss-form ss-register-form"
                  onSubmit={register}
              >
                <label>
                  Full name

                  <span className="ss-input-wrap">
                <UserRound size={18} />

                <input
                    required
                    maxLength={120}
                    autoComplete="name"
                    value={name}
                    onChange={event => setName(event.target.value)}
                    placeholder="Enter your full name"
                />
              </span>
                </label>

                <label>
                  Email address

                  <span className="ss-input-wrap">
                <Mail size={18} />

                <input
                    type="email"
                    required
                    maxLength={190}
                    autoComplete="email"
                    value={email}
                    onChange={event => setEmail(event.target.value)}
                    placeholder="you@example.com"
                />
              </span>
                </label>

                <label>
                  Phone number{' '}
                  <span className="ss-optional">(optional)</span>

                  <span className="ss-input-wrap">
                <Phone size={18} />

                <input
                    type="tel"
                    pattern="^\+?[1-9]\d{7,14}$"
                    title="Use international format, for example +919876543210"
                    autoComplete="tel"
                    value={phone}
                    onChange={event => setPhone(event.target.value)}
                    placeholder="+91 98765 43210"
                />
              </span>
                </label>

                <div className="ss-two-fields">
                  <label>
                    Password

                    <span className="ss-input-wrap">
                  <LockKeyhole size={18} />

                  <input
                      type={visible ? 'text' : 'password'}
                      required
                      minLength={8}
                      maxLength={128}
                      autoComplete="new-password"
                      value={password}
                      onChange={event => setPassword(event.target.value)}
                      placeholder="Create password"
                  />

                  <button
                      type="button"
                      className="ss-icon-button"
                      aria-label="Toggle password visibility"
                      onClick={() => setVisible(value => !value)}
                  >
                    {visible ? (
                        <EyeOff size={17} />
                    ) : (
                        <Eye size={17} />
                    )}
                  </button>
                </span>
                  </label>

                  <label>
                    Confirm password

                    <span className="ss-input-wrap">
                  <LockKeyhole size={18} />

                  <input
                      type={visibleConfirm ? 'text' : 'password'}
                      required
                      minLength={8}
                      maxLength={128}
                      autoComplete="new-password"
                      value={confirmPassword}
                      onChange={event =>
                          setConfirmPassword(event.target.value)
                      }
                      placeholder="Confirm password"
                  />

                  <button
                      type="button"
                      className="ss-icon-button"
                      aria-label="Toggle confirm password visibility"
                      onClick={() =>
                          setVisibleConfirm(value => !value)
                      }
                  >
                    {visibleConfirm ? (
                        <EyeOff size={17} />
                    ) : (
                        <Eye size={17} />
                    )}
                  </button>
                </span>
                  </label>
                </div>

                <div className="ss-password-rules">
              <span>
                <Check size={13} /> At least 8 characters
              </span>

                  <span>
                <Check size={13} /> Uppercase, lowercase and number
              </span>

                  <span>
                <Check size={13} /> One special character, no spaces
              </span>
                </div>

                <button
                    type="submit"
                    className="ss-primary-button"
                    disabled={loading}
                >
                  {loading ? (
                      <LoaderCircle className="ss-spin" size={18} />
                  ) : (
                      <>
                        Create account
                        <ArrowRight size={18} />
                      </>
                  )}
                </button>
              </form>

              <SocialLoginButtons />

              <p className="ss-terms">
                By creating an account, you agree to our{' '}
                <a href="/terms">Terms of Service</a> and{' '}
                <a href="/privacy">Privacy Policy</a>.
              </p>
            </>
        ) : (
            /* =========================================== */
            /* EMAIL OTP VERIFICATION                      */
            /* =========================================== */

            <form
                className="ss-verification-form"
                onSubmit={verify}
            >
              {/* Registered email */}
              <div className="ss-verification-email">
                <span>Enter the six-digit code sent to</span>

                <div className="ss-email-badge">
                  <Mail size={21} />
                  <strong>{email}</strong>
                </div>
              </div>

              {/* Six OTP boxes */}
              <label className="ss-otp-label">
                Six-digit email code
              </label>

              <div className="ss-otp-inputs">
                {Array.from({ length: 6 }).map((_, index) => (
                    <input
                        key={index}
                        ref={element => {
                          otpRefs.current[index] = element
                        }}
                        type="text"
                        inputMode="numeric"
                        autoComplete={
                          index === 0 ? 'one-time-code' : 'off'
                        }
                        aria-label={`Verification digit ${index + 1}`}
                        maxLength={6}
                        required
                        value={otp[index] || ''}
                        onChange={event =>
                            updateOtp(index, event.target.value)
                        }
                        onPaste={handleOtpPaste}
                        onKeyDown={event =>
                            handleOtpKeyDown(index, event)
                        }
                        onFocus={event => event.target.select()}
                    />
                ))}
              </div>

              {/* Five-minute validity */}
              <div className="ss-otp-expiry">
                <Clock size={22} />

                <span>
              Verification code is valid for{' '}
                  <strong>5 minutes</strong> and can only be used once.
            </span>
              </div>

              {/* Spam / Junk instructions */}
              <section className="ss-spam-card">
                <div className="ss-spam-illustration">
                  <div className="ss-spam-envelope">
                    <Mail size={58} strokeWidth={1.5} />
                  </div>
                </div>

                <div className="ss-spam-content">
                  <h3>Can't find the email?</h3>

                  <div className="ss-spam-highlight">
                    <Search size={19} />

                    <span>
                      Check your <strong>Spam or Junk</strong> folder.
                    </span>
                  </div>

                  <p>
                    If you find our email in Spam, open it and select{' '}
                    <strong>Report not spam</strong> or{' '}
                    <strong>Not spam</strong>.
                  </p>
                </div>
              </section>

              {/* Verify */}
              <button
                  type="submit"
                  className="ss-primary-button ss-verify-button"
                  disabled={loading || !/^\d{6}$/.test(otp)}
              >
                {loading ? (
                    <LoaderCircle className="ss-spin" size={21} />
                ) : (
                    <>
                      Verify email and continue
                      <ArrowRight size={23} />
                    </>
                )}
              </button>

              {/* Resend information */}
              <div className="ss-resend-area">
                <span>Didn't receive the code?</span>

                <span className="ss-resend-unavailable">
              Check your Spam/Junk folder or return to registration.
            </span>
              </div>

              {/* Security notice */}
              <div className="ss-security-note">
                <ShieldCheck size={20} />

                <span>
              Your verification code is private. Never share it
              with anyone.
            </span>
              </div>

              {/* Back */}
              <button
                  type="button"
                  className="ss-back-button"
                  onClick={backToRegistration}
              >
                <ArrowLeft size={15} />
                Back to registration
              </button>
            </form>
        )}
      </AuthShell>
  )
}