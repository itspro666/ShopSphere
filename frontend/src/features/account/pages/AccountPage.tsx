import { useEffect, useMemo, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { BadgeCheck, Check, ChevronDown, CircleAlert, LoaderCircle, MessageCircle, Phone, Search, ShieldCheck } from 'lucide-react'
import { useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { useAuth } from '../../auth/AuthContext'
import { accountProfileQueryKey, phoneVerificationService, type UserProfile } from '../../../services/api/phoneVerificationService'

type Country = {
  iso: string
  name: string
  dialCode: string
  flag: string
  minDigits: number
  maxDigits: number
}

// Deliberately curated list: common ShopSphere customer destinations, with India first.
const COUNTRIES: Country[] = [
  { iso: 'IN', name: 'India', dialCode: '+91', flag: '🇮🇳', minDigits: 10, maxDigits: 10 },
  { iso: 'US', name: 'United States of America', dialCode: '+1', flag: '🇺🇸', minDigits: 10, maxDigits: 10 },
  { iso: 'GB', name: 'United Kingdom', dialCode: '+44', flag: '🇬🇧', minDigits: 10, maxDigits: 10 },
  { iso: 'CA', name: 'Canada', dialCode: '+1', flag: '🇨🇦', minDigits: 10, maxDigits: 10 },
  { iso: 'AU', name: 'Australia', dialCode: '+61', flag: '🇦🇺', minDigits: 9, maxDigits: 9 },
  { iso: 'DE', name: 'Germany', dialCode: '+49', flag: '🇩🇪', minDigits: 7, maxDigits: 12 },
  { iso: 'FR', name: 'France', dialCode: '+33', flag: '🇫🇷', minDigits: 9, maxDigits: 9 },
  { iso: 'CN', name: 'China', dialCode: '+86', flag: '🇨🇳', minDigits: 11, maxDigits: 11 },
  { iso: 'JP', name: 'Japan', dialCode: '+81', flag: '🇯🇵', minDigits: 10, maxDigits: 10 },
  { iso: 'AE', name: 'United Arab Emirates', dialCode: '+971', flag: '🇦🇪', minDigits: 9, maxDigits: 9 },
  { iso: 'SA', name: 'Saudi Arabia', dialCode: '+966', flag: '🇸🇦', minDigits: 9, maxDigits: 9 },
  { iso: 'SG', name: 'Singapore', dialCode: '+65', flag: '🇸🇬', minDigits: 8, maxDigits: 8 },
  { iso: 'BD', name: 'Bangladesh', dialCode: '+880', flag: '🇧🇩', minDigits: 10, maxDigits: 10 },
  { iso: 'PK', name: 'Pakistan', dialCode: '+92', flag: '🇵🇰', minDigits: 10, maxDigits: 10 },
  { iso: 'NP', name: 'Nepal', dialCode: '+977', flag: '🇳🇵', minDigits: 10, maxDigits: 10 },
]

function splitInternationalPhone(value: string): { country: Country; nationalNumber: string } {
  const compact = value.replace(/[\s()-]/g, '')
  if (compact.startsWith('+')) {
    const match = [...COUNTRIES]
      .sort((a, b) => b.dialCode.length - a.dialCode.length)
      .find((country) => compact.startsWith(country.dialCode))
    if (match) return { country: match, nationalNumber: compact.slice(match.dialCode.length).replace(/\D/g, '') }
  }
  return { country: COUNTRIES[0], nationalNumber: compact.replace(/\D/g, '') }
}

const UNAUTHENTICATED_PROFILE_QUERY_KEY = ['account', 'profile', 'unauthenticated'] as const

function AccountPage() {
  const { login, user } = useAuth()
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const location = useLocation()
  const [searchParams] = useSearchParams()
  const returnTo = searchParams.get('returnTo')
  const safeReturnTo = returnTo?.startsWith('/') && !returnTo.startsWith('//') ? returnTo : null
  const [selectedCountry, setSelectedCountry] = useState<Country>(COUNTRIES[0])
  const [phone, setPhone] = useState('')
  const [countryOpen, setCountryOpen] = useState(false)
  const [countrySearch, setCountrySearch] = useState('')
  const [otp, setOtp] = useState('')
  const [otpRequested, setOtpRequested] = useState(false)
  const [whatsAppUrl, setWhatsAppUrl] = useState<string | null>(null)
  const [whatsAppPending, setWhatsAppPending] = useState(false)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [editingVerifiedPhone, setEditingVerifiedPhone] = useState(false)
  const countryPickerRef = useRef<HTMLDivElement>(null)
  const countrySearchRef = useRef<HTMLInputElement>(null)
  const whatsAppCompletionHandled = useRef(false)

  const userId = user?.userId
  const profileQueryKey = useMemo(
    () => userId ? accountProfileQueryKey(userId) : UNAUTHENTICATED_PROFILE_QUERY_KEY,
    [userId],
  )
  const profileQuery = useQuery({
    queryKey: profileQueryKey,
    queryFn: phoneVerificationService.getProfile,
    enabled: Boolean(user?.userId),
    staleTime: 0,
  })
  const profile = profileQuery.data
  const internationalPhone = `${selectedCountry.dialCode}${phone}`
  const whatsAppStatusQuery = useQuery({
    queryKey: ['account', 'phone-whatsapp-status', user?.userId],
    queryFn: phoneVerificationService.getWhatsAppPhoneStatus,
    enabled: Boolean(user?.userId && whatsAppPending),
    staleTime: 0,
    refetchInterval: (query) => {
      const status = query.state.data
      return whatsAppPending && !(status?.phoneVerified && status.phone === internationalPhone)
        ? 10000
        : false
    },
    refetchIntervalInBackground: false,
  })
  const whatsAppVerified = Boolean(
    whatsAppPending
    && whatsAppStatusQuery.data?.phoneVerified
    && whatsAppStatusQuery.data.phone === internationalPhone,
  )
  const whatsAppAwaiting = whatsAppPending && !whatsAppVerified

  useEffect(() => {
    if (!whatsAppVerified || whatsAppCompletionHandled.current) return
    whatsAppCompletionHandled.current = true
    if (whatsAppStatusQuery.data?.auth) login(whatsAppStatusQuery.data.auth)
    void queryClient.invalidateQueries({ queryKey: profileQueryKey })
    if (safeReturnTo) {
      navigate(safeReturnTo, { replace: true, state: { from: location.pathname } })
    }
  }, [whatsAppVerified, whatsAppStatusQuery.data, queryClient, profileQueryKey, safeReturnTo, navigate, location.pathname, login])

  useEffect(() => {
    if (!countryOpen) return
    const handlePointerDown = (event: PointerEvent) => {
      if (event.target instanceof Node && !countryPickerRef.current?.contains(event.target)) {
        setCountryOpen(false)
      }
    }
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setCountryOpen(false)
    }
    document.addEventListener('pointerdown', handlePointerDown)
    document.addEventListener('keydown', handleKeyDown)
    countrySearchRef.current?.focus()
    return () => {
      document.removeEventListener('pointerdown', handlePointerDown)
      document.removeEventListener('keydown', handleKeyDown)
    }
  }, [countryOpen])

  const filteredCountries = useMemo(() => {
    const term = countrySearch.trim().toLocaleLowerCase()
    if (!term) return COUNTRIES
    return COUNTRIES.filter((country) =>
      country.name.toLocaleLowerCase().includes(term)
      || country.dialCode.includes(term)
      || country.iso.toLocaleLowerCase() === term,
    )
  }, [countrySearch])

  const requestWhatsApp = useMutation({
    mutationFn: (value: string) => phoneVerificationService.requestWhatsAppVerification(value),
    onSuccess: (response) => {
      whatsAppCompletionHandled.current = false
      setError('')
      setOtpRequested(false)
      setOtp('')
      setWhatsAppUrl(response.whatsappUrl)
      setWhatsAppPending(!response.verified)
      if (response.verified) setEditingVerifiedPhone(false)
      setMessage(response.message)
      void queryClient.invalidateQueries({ queryKey: profileQueryKey })
    },
    onError: (reason: unknown) => {
      setError(phoneVerificationService.getErrorMessage(reason, 'Could not start WhatsApp verification. Please try again.'))
      setMessage('')
    },
  })

  const requestOtp = useMutation({
    mutationFn: (value: string) => phoneVerificationService.requestPhoneOtp(value),
    onSuccess: (response) => {
      setOtpRequested(true)
      setOtp('')
      setError('')
      setMessage(response.message || 'Verification code sent. Check your SMS provider or local development console.')
      void queryClient.invalidateQueries({ queryKey: profileQueryKey })
    },
    onError: (reason: unknown) => {
      setError(phoneVerificationService.getErrorMessage(reason, 'Could not send the verification code. Please try again.'))
      setMessage('')
    },
  })

  const verifyOtp = useMutation({
    mutationFn: () => phoneVerificationService.verifyPhoneOtp(otp),
    onSuccess: async (response) => {
      login(response)
      setOtpRequested(false)
      setOtp('')
      setError('')
      setMessage('Your phone number has been verified successfully.')
      const updated: UserProfile | undefined = profile
        ? { ...profile, phone: internationalPhone, phoneVerified: true }
        : undefined
      if (updated) queryClient.setQueryData(profileQueryKey, updated)
      await queryClient.invalidateQueries({ queryKey: profileQueryKey })
      if (safeReturnTo) navigate(safeReturnTo, { replace: true, state: { from: location.pathname } })
    },
    onError: (reason: unknown) => {
      setError(phoneVerificationService.getErrorMessage(reason, 'The code is invalid or expired. Request a new code and try again.'))
      setMessage('')
    },
  })

  const currentPhone = profile?.phone ?? ''
  const phoneVerified = profile?.phoneVerified ?? user?.phoneVerified ?? false
  const displayPhone = currentPhone || 'No phone number added'
  const busy = requestOtp.isPending || verifyOtp.isPending || requestWhatsApp.isPending

  function beginPhoneEdit() {
    whatsAppCompletionHandled.current = false
    const parsed = splitInternationalPhone(currentPhone)
    setSelectedCountry(parsed.country)
    setPhone(parsed.nationalNumber)
    setEditingVerifiedPhone(true)
    setOtpRequested(false)
    setWhatsAppPending(false)
    setWhatsAppUrl(null)
    setMessage('')
    setError('')
  }

  function validatePhone(): string | null {
    const national = phone.replace(/\D/g, '')
    if (national.length < selectedCountry.minDigits || national.length > selectedCountry.maxDigits) {
      return `Enter a valid ${selectedCountry.name} phone number (${selectedCountry.minDigits}${selectedCountry.minDigits === selectedCountry.maxDigits ? '' : `–${selectedCountry.maxDigits}`} digits).`
    }
    return null
  }

  function handleRequestWhatsApp() {
    setError('')
    setMessage('')
    const validationError = validatePhone()
    if (validationError) {
      setError(validationError)
      return
    }
    requestWhatsApp.mutate(internationalPhone)
  }

  function handleRequestOtp() {
    setError('')
    setMessage('')
    setWhatsAppPending(false)
    setWhatsAppUrl(null)
    const validationError = validatePhone()
    if (validationError) {
      setError(validationError)
      return
    }
    requestOtp.mutate(internationalPhone)
  }

  function handleVerifyOtp(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    setMessage('')
    if (!/^\d{6}$/.test(otp)) {
      setError('Enter the 6-digit verification code.')
      return
    }
    verifyOtp.mutate()
  }

  function chooseCountry(country: Country) {
    setSelectedCountry(country)
    setCountryOpen(false)
    setCountrySearch('')
    setError('')
  }

  if (profileQuery.isLoading) {
    return <section className="mx-auto max-w-4xl px-5 py-20 text-center text-sm text-muted"><LoaderCircle className="mx-auto mb-3 animate-spin" />Loading your account…</section>
  }

  if (profileQuery.isError) {
    return <section className="mx-auto max-w-4xl px-5 py-16"><div role="alert" className="rounded-2xl border border-red-200 bg-red-50 p-5 text-sm text-red-800">{phoneVerificationService.getErrorMessage(profileQuery.error, 'Could not load your account. Please sign in again and retry.')}</div><button type="button" onClick={() => void profileQuery.refetch()} className="mt-4 rounded-xl bg-burgundy px-5 py-3 text-sm font-bold text-white">Try again</button></section>
  }

  return (
    <div className="mx-auto max-w-5xl px-5 py-10 sm:px-6 sm:py-14">
      <p className="text-xs font-bold uppercase tracking-[0.18em] text-burgundy">Your ShopSphere profile</p>
      <h1 className="mt-2 text-3xl font-bold tracking-tight text-ink sm:text-4xl">Account &amp; security</h1>
      <p className="mt-2 text-sm text-muted">Manage your delivery contact and account verification.</p>

      <section className="mt-8 rounded-2xl border border-line bg-white p-5 shadow-sm sm:p-7">
        <div className="flex items-start gap-3">
          <span className="grid h-11 w-11 shrink-0 place-items-center rounded-xl bg-burgundy/10 text-burgundy"><Phone size={20} /></span>
          <div className="min-w-0 flex-1">
            <div className="flex flex-wrap items-center gap-2">
              <h2 className="text-lg font-bold text-ink">Delivery phone number</h2>
              {phoneVerified
                ? <span className="inline-flex items-center gap-1 rounded-full bg-emerald-50 px-2.5 py-1 text-[11px] font-bold text-emerald-700"><BadgeCheck size={13} /> Verified</span>
                : <span className="inline-flex items-center gap-1 rounded-full bg-amber-50 px-2.5 py-1 text-[11px] font-bold text-amber-800"><CircleAlert size={13} /> Verification required</span>}
            </div>
            <p className="mt-1 break-all text-sm text-muted">{displayPhone}</p>
          </div>
        </div>

        {phoneVerified && (!editingVerifiedPhone || whatsAppVerified) ? (
          <div className="mt-6 rounded-xl border border-emerald-200 bg-emerald-50 p-4">
            <p className="text-sm font-semibold text-emerald-900">Your delivery number is verified.</p>
            <p className="mt-1 text-xs leading-5 text-emerald-800">ShopSphere can use this number for delivery coordination and order updates.</p>
            <button type="button" onClick={beginPhoneEdit} className="mt-3 text-xs font-bold text-emerald-900 underline underline-offset-4">Change phone number</button>
          </div>
        ) : (
          <div className="mt-6 space-y-4">
            <div className="grid gap-4 md:grid-cols-[minmax(230px,0.8fr)_minmax(280px,1.2fr)]">
              <div ref={countryPickerRef} className="relative">
                <label className="mb-2 block text-xs font-semibold text-ink" id="country-region-label">Country / Region</label>
                <button
                  type="button"
                  aria-labelledby="country-region-label"
                  aria-haspopup="listbox"
                  aria-expanded={countryOpen}
                  onClick={() => setCountryOpen((open) => !open)}
                  disabled={busy || otpRequested || whatsAppAwaiting}
                  className="flex min-h-[52px] w-full items-center justify-between gap-3 rounded-xl border border-line bg-white px-4 py-3 text-left text-sm text-ink outline-none transition hover:border-burgundy/60 focus:border-burgundy focus:ring-2 focus:ring-burgundy/10 disabled:cursor-not-allowed disabled:bg-stone-50"
                >
                  <span className="flex min-w-0 items-center gap-3"><span className="text-xl leading-none" aria-hidden="true">{selectedCountry.flag}</span><span className="truncate font-medium">{selectedCountry.name} ({selectedCountry.dialCode})</span></span>
                  <ChevronDown size={17} className={`shrink-0 text-muted transition-transform ${countryOpen ? 'rotate-180' : ''}`} />
                </button>
                {countryOpen && (
                  <div className="absolute left-0 top-full z-30 mt-2 w-full min-w-[290px] overflow-hidden rounded-2xl border border-line bg-white p-2 shadow-[0_18px_45px_rgba(25,20,20,0.18)]">
                    <label className="flex items-center gap-2 rounded-xl border border-line px-3 py-2.5 text-muted focus-within:border-burgundy">
                      <Search size={15} className="shrink-0" />
                      <input
                        ref={countrySearchRef}
                        type="search"
                        value={countrySearch}
                        onChange={(event) => setCountrySearch(event.target.value)}
                        placeholder="Search country or code..."
                        aria-label="Search country or calling code"
                        className="w-full bg-transparent text-sm text-ink outline-none placeholder:text-muted"
                      />
                    </label>
                    <ul role="listbox" aria-label="Countries" className="mt-2 max-h-64 overflow-y-auto">
                      {filteredCountries.map((country) => {
                        const selected = country.iso === selectedCountry.iso
                        return (
                          <li key={country.iso}>
                            <button
                              type="button"
                              role="option"
                              aria-selected={selected}
                              onClick={() => chooseCountry(country)}
                              className={`flex w-full items-center gap-3 rounded-lg px-3 py-2.5 text-left text-sm transition hover:bg-stone-100 ${selected ? 'bg-burgundy/10 text-ink' : 'text-ink'}`}
                            >
                              <span className="text-xl leading-none" aria-hidden="true">{country.flag}</span>
                              <span className="min-w-0 flex-1 truncate">{country.name} <span className="ml-1 text-muted">({country.dialCode})</span></span>
                              {selected && <Check size={16} className="shrink-0 text-burgundy" />}
                            </button>
                          </li>
                        )
                      })}
                      {filteredCountries.length === 0 && <li className="px-3 py-5 text-center text-xs text-muted">No matching country found.</li>}
                    </ul>
                  </div>
                )}
              </div>

              <label className="block text-xs font-semibold text-ink">Phone number
                <input
                  type="tel"
                  inputMode="numeric"
                  autoComplete="tel-national"
                  maxLength={selectedCountry.maxDigits}
                  placeholder={selectedCountry.iso === 'IN' ? '9876543210' : 'Enter phone number'}
                  value={phone}
                  onChange={(event) => setPhone(event.target.value.replace(/\D/g, '').slice(0, selectedCountry.maxDigits))}
                  className="mt-2 min-h-[52px] w-full rounded-xl border border-line bg-white px-4 py-3 text-sm text-ink outline-none transition focus:border-burgundy focus:ring-2 focus:ring-burgundy/10"
                  required
                  disabled={busy || otpRequested || whatsAppAwaiting}
                />
                <span className="mt-2 block text-xs font-normal leading-5 text-muted">Enter your phone number without the country code.</span>
              </label>
            </div>

            {!otpRequested && (
              <div className="flex flex-wrap gap-3">
                <button type="button" onClick={handleRequestWhatsApp} disabled={busy || whatsAppAwaiting || phone.length < selectedCountry.minDigits} className="inline-flex min-h-[52px] items-center justify-center gap-2 rounded-xl bg-emerald-600 px-6 py-3 text-sm font-bold text-white transition hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-60">
                  {requestWhatsApp.isPending ? <LoaderCircle size={15} className="animate-spin" /> : <MessageCircle size={17} />}
                  Verify with WhatsApp
                </button>
                <button type="button" onClick={handleRequestOtp} disabled={busy || phone.length < selectedCountry.minDigits} className="inline-flex min-h-[52px] items-center justify-center gap-2 rounded-xl border border-line px-5 py-3 text-sm font-semibold text-muted transition hover:border-burgundy hover:text-ink disabled:cursor-not-allowed disabled:opacity-60">
                  {requestOtp.isPending && <LoaderCircle size={15} className="animate-spin" />}
                  Use SMS instead
                </button>
              </div>
            )}
            {whatsAppAwaiting && whatsAppUrl && (
              <div className="space-y-2 rounded-xl border border-emerald-200 bg-emerald-50 p-4">
                <p className="text-sm font-semibold text-emerald-900">One more step: send the WhatsApp message</p>
                <p className="text-xs leading-5 text-emerald-800">Tap below and send the pre-filled message from the WhatsApp account for {internationalPhone}. Keep this page open; ShopSphere checks verification automatically.</p>
                <a href={whatsAppUrl} target="_blank" rel="noopener noreferrer" className="inline-flex min-h-[44px] items-center justify-center gap-2 rounded-xl bg-emerald-700 px-5 py-3 text-sm font-bold text-white hover:bg-emerald-800">
                  <MessageCircle size={16} /> Open WhatsApp
                </a>
                <button type="button" onClick={() => { setWhatsAppPending(false); setWhatsAppUrl(null) }} className="ml-3 text-xs font-semibold text-emerald-900 underline underline-offset-4">Cancel</button>
              </div>
            )}
            {otpRequested && (
              <div className="space-y-4 rounded-xl border border-line bg-stone-50 p-4">
                <div><h3 className="text-sm font-bold text-ink">Enter your verification code</h3><p className="mt-1 text-xs leading-5 text-muted">A 6-digit code was requested for {internationalPhone}. It expires in 5 minutes. In local console mode, check the user-service logs.</p></div>
                <form onSubmit={handleVerifyOtp} className="space-y-3">
                  <label className="block text-xs font-semibold text-ink">6-digit code
                    <input type="text" inputMode="numeric" autoComplete="one-time-code" pattern="[0-9]{6}" maxLength={6} value={otp} onChange={(event) => setOtp(event.target.value.replace(/\D/g, '').slice(0, 6))} className="mt-2 w-full rounded-xl border border-line bg-white px-4 py-3 text-center text-lg font-bold tracking-[0.35em] text-ink outline-none focus:border-burgundy" required />
                  </label>
                  <div className="flex flex-wrap gap-2">
                    <button type="submit" disabled={busy || otp.length !== 6} className="inline-flex items-center gap-2 rounded-xl bg-burgundy px-5 py-3 text-sm font-bold text-white disabled:opacity-60">{verifyOtp.isPending && <LoaderCircle size={15} className="animate-spin" />}Verify phone</button>
                    <button type="button" disabled={busy} onClick={() => { setOtpRequested(false); setOtp(''); setMessage('') }} className="rounded-xl border border-line px-4 py-3 text-sm font-semibold text-muted">Change number</button>
                    <button type="button" disabled={busy} onClick={() => requestOtp.mutate(internationalPhone)} className="rounded-xl border border-line px-4 py-3 text-sm font-semibold text-muted">Resend code</button>
                  </div>
                </form>
              </div>
            )}
          </div>
        )}

        {error && <div role="alert" className="mt-4 rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-800">{error}</div>}
        {(whatsAppVerified ? 'Your WhatsApp phone number has been verified successfully.' : message) && <div role="status" className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-800">{whatsAppVerified ? 'Your WhatsApp phone number has been verified successfully.' : message}</div>}
      </section>

      <div className="mt-5 flex items-start gap-2 rounded-xl border border-line bg-white/70 p-4 text-xs leading-5 text-muted"><ShieldCheck size={15} className="mt-0.5 shrink-0 text-burgundy" />WhatsApp verification uses a short-lived, single-use challenge matched against the incoming WhatsApp sender. SMS OTP remains available as a fallback and may incur carrier/provider charges.</div>
      {safeReturnTo && !phoneVerified && <p className="mt-4 text-xs text-muted">After verification, ShopSphere will return you to checkout.</p>}
    </div>
  )
}

export default AccountPage
