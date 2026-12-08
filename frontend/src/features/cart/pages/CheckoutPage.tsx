import { useMemo, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ArrowLeft, CheckCircle2, ShieldCheck, Truck } from 'lucide-react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { useAuth } from '../../auth/AuthContext'
import { useCart } from '../CartContext'
import { orderService, type DeliveryAddress } from '../../../services/api/orderService'
import { accountProfileQueryKey, phoneVerificationService } from '../../../services/api/phoneVerificationService'
import { authSession } from '../../auth/services/authSession'
import { paymentService } from '../../../services/api/paymentService'

const money = (value: number) => new Intl.NumberFormat('en-IN', {
  style: 'currency', currency: 'INR', maximumFractionDigits: 2,
}).format(value)

const CHECKOUT_ATTEMPT_KEY = 'shopsphere_checkout_attempt_v1'

declare global {
  interface Window {
    Razorpay?: new (options: Record<string, unknown>) => { open: () => void }
  }
}

async function loadRazorpay(): Promise<void> {
  if (window.Razorpay) return
  await new Promise<void>((resolve, reject) => {
    const script = document.createElement('script')
    script.src = 'https://checkout.razorpay.com/v1/checkout.js'
    script.onload = () => resolve()
    script.onerror = () => reject(new Error('Online payment checkout could not be loaded.'))
    document.body.appendChild(script)
  })
}

function emptyDeliveryAddress(): DeliveryAddress {
  return {
    recipientName: '', addressLine1: '', addressLine2: '', city: '', state: '',
    postalCode: '', country: 'India', landmark: '',
  }
}

function assertCheckoutSession(userId: string, accessToken: string): void {
  const activeSession = authSession.get()
  if (activeSession?.userId !== userId || activeSession.accessToken !== accessToken) {
    throw new Error('Your ShopSphere account changed during checkout. Please review your cart and try again.')
  }
}

interface CheckoutAttempt {
  fingerprintHash: string
  key: string
  snapshotSynced: boolean
  createdAt: number
}

async function hashFingerprint(value: string): Promise<string> {
  if (globalThis.crypto?.subtle) {
    const digest = await globalThis.crypto.subtle.digest('SHA-256', new TextEncoder().encode(value))
    return Array.from(new Uint8Array(digest), (byte) => byte.toString(16).padStart(2, '0')).join('')
  }
  // Fallback is only a local matching token; it is not used for security decisions.
  let hash = 2166136261
  for (let index = 0; index < value.length; index += 1) {
    hash ^= value.charCodeAt(index)
    hash = Math.imul(hash, 16777619)
  }
  return (hash >>> 0).toString(16)
}

async function getCheckoutAttempt(fingerprint: string, userId: string): Promise<CheckoutAttempt> {
  const fingerprintHash = await hashFingerprint(fingerprint)
  const storageKey = `${CHECKOUT_ATTEMPT_KEY}:${userId}`
  try {
    const stored = localStorage.getItem(storageKey)
    if (stored) {
      const parsed = JSON.parse(stored) as CheckoutAttempt
      const isFresh = Date.now() - parsed.createdAt < 24 * 60 * 60 * 1000
      if (parsed.fingerprintHash === fingerprintHash && parsed.key && isFresh) return parsed
    }
    const attempt: CheckoutAttempt = {
      fingerprintHash,
      key: globalThis.crypto?.randomUUID?.() ?? `checkout-${Date.now()}-${Math.random().toString(36).slice(2)}`,
      snapshotSynced: false,
      createdAt: Date.now(),
    }
    localStorage.setItem(storageKey, JSON.stringify(attempt))
    return attempt
  } catch {
    return {
      fingerprintHash,
      key: globalThis.crypto?.randomUUID?.() ?? `checkout-${Date.now()}`,
      snapshotSynced: false,
      createdAt: Date.now(),
    }
  }
}

function markSnapshotSynced(attempt: CheckoutAttempt, userId: string) {
  try {
    localStorage.setItem(`${CHECKOUT_ATTEMPT_KEY}:${userId}`, JSON.stringify({ ...attempt, snapshotSynced: true }))
  } catch {
    // Backend idempotency still protects retries within the active page lifetime.
  }
}

function CheckoutPage() {
  const navigate = useNavigate()
  const { user, isAuthenticated } = useAuth()
  const { lines, subtotal, clearCart, isReady: cartReady, isSyncing: cartSyncing, syncError: cartSyncError, retrySync } = useCart()
  const accountId = user?.userId ?? null
  const profileQuery = useQuery({
    queryKey: user?.userId ? accountProfileQueryKey(user.userId) : ['account', 'profile', 'unauthenticated'],
    queryFn: phoneVerificationService.getProfile,
    enabled: Boolean(user?.userId),
    staleTime: 0,
  })
  const paymentModeQuery = useQuery({ queryKey: ['payment', 'mode'], queryFn: paymentService.getMode, staleTime: 60_000 })
  const razorpayEnabled = paymentModeQuery.data?.provider?.trim().toUpperCase() === 'RAZORPAY'
  const currentProfile = profileQuery.data
  const phoneVerified = Boolean(
    user?.userId &&
    currentProfile &&
    currentProfile.id === user.userId &&
    currentProfile.phoneVerified &&
    currentProfile.phone?.trim(),
  )
  const [formState, setFormState] = useState<{ accountId: string | null; value: DeliveryAddress }>(() => ({
    accountId,
    value: emptyDeliveryAddress(),
  }))
  const form = formState.accountId === accountId ? formState.value : emptyDeliveryAddress()
  const [error, setError] = useState('')
  const [paymentMethod, setPaymentMethod] = useState<'COD' | 'RAZORPAY'>('COD')

  const itemSnapshot = useMemo(() => lines.map(({ product, quantity }) => ({ productId: product.id, quantity })), [lines])

  const checkout = useMutation({
    mutationFn: async () => {
      if (!cartReady || cartSyncing || cartSyncError) throw new Error('Your account cart must finish synchronizing before checkout. Return to your cart and retry synchronization.')
      if (paymentMethod === 'RAZORPAY' && !razorpayEnabled) throw new Error('Online payment is not currently enabled. Choose Cash on Delivery or try again later.')
      if (!lines.length) throw new Error('Your cart is empty.')
      const startingSession = authSession.get()
      if (!user?.userId || !startingSession || startingSession.userId !== user.userId) {
        throw new Error('Your ShopSphere session changed. Sign in again before placing this order.')
      }
      // Re-read the authenticated profile immediately before checkout; the cached
      // login response is not authoritative for delivery-phone verification.
      const freshProfile = await phoneVerificationService.getProfile()
      assertCheckoutSession(user.userId, startingSession.accessToken)
      if (freshProfile.id !== user.userId) {
        throw new Error('The authenticated profile does not match your current account.')
      }
      if (!freshProfile.phoneVerified || !freshProfile.phone?.trim()) {
        throw new Error('Verify your delivery phone number before placing this order.')
      }
      const normalizedAddress: DeliveryAddress = {
        recipientName: form.recipientName.trim(),
        addressLine1: form.addressLine1.trim(),
        addressLine2: form.addressLine2?.trim() || undefined,
        city: form.city.trim(),
        state: form.state.trim(),
        postalCode: form.postalCode.trim(),
        country: 'India',
        landmark: form.landmark?.trim() || undefined,
      }
      const fingerprint = JSON.stringify({ items: itemSnapshot, address: normalizedAddress, paymentMethod })
      const attempt = await getCheckoutAttempt(fingerprint, user.userId)
      assertCheckoutSession(user.userId, startingSession.accessToken)
      if (!attempt.snapshotSynced) {
        await orderService.replaceCartSnapshot(itemSnapshot)
        assertCheckoutSession(user.userId, startingSession.accessToken)
        markSnapshotSynced(attempt, user.userId)
      }
      assertCheckoutSession(user.userId, startingSession.accessToken)
      const order = await orderService.checkout(
        { paymentMethod, delivery: true, deliveryAddress: normalizedAddress },
        attempt.key,
      )
      if (paymentMethod === 'RAZORPAY') {
        if (!order.providerOrderId || !order.paymentKeyId) throw new Error('Online payment was not initialized for this order.')
        await loadRazorpay()
        if (!window.Razorpay) throw new Error('Online payment checkout is unavailable.')
        await new Promise<void>((resolve, reject) => {
          const checkout = new window.Razorpay!({
            key: order.paymentKeyId,
            order_id: order.providerOrderId,
            amount: Math.round(order.totalAmount * 100),
            currency: order.currency,
            name: 'ShopSphere',
            description: 'ShopSphere order',
            prefill: { name: normalizedAddress.recipientName, contact: freshProfile.phone },
            handler: async (response: { razorpay_order_id?: string; razorpay_payment_id?: string; razorpay_signature?: string }) => {
              try {
                if (!response.razorpay_order_id || !response.razorpay_payment_id || !response.razorpay_signature) throw new Error('Payment confirmation was incomplete.')
                await paymentService.verify({ orderId: order.id, razorpayOrderId: response.razorpay_order_id, razorpayPaymentId: response.razorpay_payment_id, razorpaySignature: response.razorpay_signature })
                resolve()
              } catch (reason) { reject(reason) }
            },
            modal: { ondismiss: () => reject(new Error('Online payment was cancelled. Your order remains pending until payment is confirmed.')) },
          })
          checkout.open()
        })
      }
      return { order, userId: user.userId, accessToken: startingSession.accessToken }
    },
    onSuccess: ({ order, userId, accessToken }) => {
      // A response from an old in-flight checkout must not clear the next user's cart.
      if (authSession.get()?.userId !== userId || authSession.get()?.accessToken !== accessToken) return
      localStorage.removeItem(`${CHECKOUT_ATTEMPT_KEY}:${userId}`)
      clearCart()
      navigate(`/orders/${encodeURIComponent(order.id)}`, { replace: true, state: { justPlaced: true } })
    },
    onError: (reason: unknown) => {
      const message = reason instanceof Error ? reason.message : 'We could not place your order. Please try again.'
      setError(message)
    },
  })

  function update<K extends keyof DeliveryAddress>(field: K, value: DeliveryAddress[K]) {
    setFormState((current) => ({
      accountId,
      value: { ...(current.accountId === accountId ? current.value : emptyDeliveryAddress()), [field]: value },
    }))
  }

  if (!isAuthenticated) {
    return <section className="mx-auto max-w-2xl px-5 py-20 text-center"><h1 className="text-2xl font-bold text-ink">Sign in to continue</h1><p className="mt-3 text-sm text-muted">Your order and delivery details are protected by your ShopSphere account.</p><Link className="mt-6 inline-flex rounded-xl bg-burgundy px-6 py-3 text-sm font-bold text-white" to="/login">Sign in</Link></section>
  }

  if (!cartReady) {
    return <section className="mx-auto max-w-2xl px-5 py-20 text-center"><h1 className="text-2xl font-bold text-ink">Loading your account cart</h1><p className="mt-3 text-sm text-muted">Checkout will be available after the Order Service confirms your cart.</p>{cartSyncError && <p role="alert" className="mt-4 text-sm text-red-700">{cartSyncError}</p>}<button type="button" onClick={retrySync} className="mt-5 rounded-xl bg-burgundy px-5 py-3 text-sm font-bold text-white">Retry cart loading</button></section>
  }

  if (!lines.length) {
    return <section className="mx-auto max-w-2xl px-5 py-20 text-center"><h1 className="text-2xl font-bold text-ink">Your cart is empty</h1>{cartSyncError && <div role="alert" className="mt-4 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">ShopSphere has not confirmed the latest cart update. {cartSyncError}<button type="button" className="mt-2 block w-full font-bold underline" onClick={retrySync}>Retry synchronization</button></div>}<Link className="mt-6 inline-flex rounded-xl bg-burgundy px-6 py-3 text-sm font-bold text-white" to="/products">Continue shopping</Link></section>
  }

  const inputClass = 'mt-2 w-full rounded-xl border border-line bg-white px-3.5 py-3 text-sm text-ink outline-none transition focus:border-burgundy focus:ring-2 focus:ring-burgundy/10'

  return (
    <div className="mx-auto max-w-none px-5 py-9 sm:px-6 sm:py-12">
      <Link to="/cart" className="inline-flex items-center gap-2 text-sm font-semibold text-muted hover:text-burgundy"><ArrowLeft size={16} /> Back to cart</Link>
      <div className="mt-5"><p className="eyebrow">Secure checkout</p><h1 className="mt-2 text-3xl font-bold tracking-tight text-ink sm:text-4xl">Delivery & order review</h1><p className="mt-2 text-sm text-muted">Your final price and available stock are revalidated by ShopSphere before the order is accepted.</p></div>
      <div className="mt-8 grid items-start gap-7 lg:grid-cols-[1fr_380px]">
        <form onSubmit={(event) => { event.preventDefault(); setError(''); checkout.mutate() }} className="space-y-6">
          <section className="rounded-2xl border border-line bg-white p-5 sm:p-7">
            <div className="flex items-center gap-3"><span className="grid h-10 w-10 place-items-center rounded-xl bg-burgundy/10 text-burgundy"><Truck size={19} /></span><div><h2 className="text-lg font-bold text-ink">Delivery address</h2><p className="text-xs text-muted">India delivery · 6-digit PIN code</p></div></div>
            {!phoneVerified && (
              <div className="mt-5 flex flex-col gap-3 rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-950 sm:flex-row sm:items-center sm:justify-between">
                <div>
                  <p className="font-semibold">Phone verification required</p>
                  <p className="mt-1 text-amber-900">Verify your delivery phone number before placing this order.</p>
                </div>
                <Link
                  to="/account?returnTo=%2Fcheckout"
                  className="inline-flex shrink-0 items-center justify-center rounded-lg bg-burgundy px-4 py-2.5 text-xs font-bold text-white transition hover:bg-ink"
                >
                  Verify phone number
                </Link>
              </div>
            )}
            <div className="mt-6 grid gap-4 sm:grid-cols-2">
              <label className="text-xs font-semibold text-ink sm:col-span-2">Recipient name<input className={inputClass} autoComplete="name" maxLength={100} required value={form.recipientName} onChange={(e) => update('recipientName', e.target.value)} /></label>
              <label className="text-xs font-semibold text-ink sm:col-span-2">Address line 1<input className={inputClass} autoComplete="address-line1" maxLength={180} required value={form.addressLine1} onChange={(e) => update('addressLine1', e.target.value)} /></label>
              <label className="text-xs font-semibold text-ink sm:col-span-2">Address line 2 (optional)<input className={inputClass} autoComplete="address-line2" maxLength={180} value={form.addressLine2} onChange={(e) => update('addressLine2', e.target.value)} /></label>
              <label className="text-xs font-semibold text-ink">City<input className={inputClass} autoComplete="address-level2" maxLength={80} required value={form.city} onChange={(e) => update('city', e.target.value)} /></label>
              <label className="text-xs font-semibold text-ink">State<input className={inputClass} autoComplete="address-level1" maxLength={80} required value={form.state} onChange={(e) => update('state', e.target.value)} /></label>
              <label className="text-xs font-semibold text-ink">PIN code<input className={inputClass} inputMode="numeric" autoComplete="postal-code" pattern="[0-9]{6}" maxLength={6} minLength={6} required value={form.postalCode} onChange={(e) => update('postalCode', e.target.value.replace(/\D/g, '').slice(0, 6))} /></label>
              <label className="text-xs font-semibold text-ink">Country<input className={`${inputClass} bg-stone-50`} value="India" readOnly /></label>
              <label className="text-xs font-semibold text-ink sm:col-span-2">Landmark (optional)<input className={inputClass} maxLength={180} value={form.landmark} onChange={(e) => update('landmark', e.target.value)} /></label>
            </div>
            <p className="mt-4 text-xs text-muted">Delivery phone is taken from your verified ShopSphere profile and saved with this order. It cannot be changed in this form.</p>
          </section>
          <section className="rounded-2xl border border-line bg-white p-5 sm:p-7">
            <h2 className="text-lg font-bold text-ink">Payment method</h2>
            <div className="mt-4 space-y-3"><label className="flex cursor-pointer items-start gap-3 rounded-xl border border-burgundy/30 bg-burgundy/[0.04] p-4"><input className="mt-1 accent-burgundy" type="radio" name="paymentMethod" checked={paymentMethod === 'COD'} onChange={() => setPaymentMethod('COD')} /><span><p className="text-sm font-bold text-ink">Cash on Delivery</p><p className="mt-1 text-xs leading-5 text-muted">Pay when your order is delivered.</p></span></label><label className={`flex items-start gap-3 rounded-xl border border-line p-4 ${razorpayEnabled ? 'cursor-pointer' : 'cursor-not-allowed opacity-60'}`}><input className="mt-1 accent-burgundy" type="radio" name="paymentMethod" disabled={!razorpayEnabled} checked={paymentMethod === 'RAZORPAY'} onChange={() => setPaymentMethod('RAZORPAY')} /><span><p className="text-sm font-bold text-ink">Pay online with Razorpay</p><p className="mt-1 text-xs leading-5 text-muted">{razorpayEnabled ? 'Payment opens in Razorpay Checkout and is server-verified before confirmation.' : paymentModeQuery.isLoading ? 'Checking online payment availability…' : 'Online payment is not enabled for this environment.'}</p></span></label></div>
          </section>
          {cartSyncError && <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">Your cart is not synchronized with ShopSphere. <button type="button" className="font-bold underline" onClick={retrySync}>Retry synchronization</button></div>}
          {cartSyncing && <p role="status" className="text-xs text-muted">Saving your cart to ShopSphere…</p>}
          {error && <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">{error}</div>}
          {profileQuery.isError && <div role="alert" className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">We could not confirm your delivery-phone verification. <button type="button" className="font-bold underline" onClick={() => void profileQuery.refetch()}>Try again</button></div>}
          {profileQuery.isLoading && <p role="status" className="text-xs text-muted">Checking your verified delivery phone…</p>}
          {paymentModeQuery.isError && <p role="alert" className="text-xs text-amber-900">Online payment availability could not be confirmed; Cash on Delivery remains available.</p>}
          <button type="submit" disabled={checkout.isPending || !cartReady || cartSyncing || Boolean(cartSyncError) || profileQuery.isLoading || profileQuery.isError || !phoneVerified} className="flex w-full items-center justify-center gap-2 rounded-xl bg-burgundy px-5 py-4 text-sm font-bold text-white transition hover:bg-ink disabled:cursor-not-allowed disabled:opacity-50">{checkout.isPending ? 'Validating & placing order…' : paymentMethod === 'COD' ? 'Place Cash on Delivery order' : 'Continue to secure online payment'} <CheckCircle2 size={17} /></button>
          <p className="flex items-center justify-center gap-2 text-[11px] text-muted"><ShieldCheck size={14} /> Order total and stock are confirmed by the backend, not the browser.</p>
        </form>
        <aside className="rounded-2xl border border-line bg-white p-5 sm:p-6 lg:sticky lg:top-28"><h2 className="text-lg font-bold text-ink">Order summary</h2><div className="mt-5 space-y-4">{lines.map(({ product, quantity }) => <div key={product.id} className="flex justify-between gap-4 text-sm"><div className="min-w-0"><p className="truncate font-semibold text-ink">{product.name}</p><p className="mt-1 text-xs text-muted">Qty {quantity}</p></div><span className="shrink-0 font-semibold text-ink">{money(product.price * quantity)}</span></div>)}</div><div className="my-5 border-t border-line" /><div className="flex justify-between text-sm text-muted"><span>Estimated subtotal</span><span>{money(subtotal)}</span></div><p className="mt-3 text-[11px] leading-5 text-muted">This is an estimate. The order response contains the authoritative total calculated from the live catalogue.</p></aside>
      </div>
    </div>
  )
}

export default CheckoutPage
