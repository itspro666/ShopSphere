import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowRight, Ban, CheckCircle2, Package, RefreshCw, X } from 'lucide-react'
import { orderService } from '../../../services/api/orderService'
import { useAuth } from '../../auth/AuthContext'
import { authSession } from '../../auth/services/authSession'

const money = (value: number) => new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 2 }).format(value)
const statusTone = (status: string) => status === 'CONFIRMED' ? 'bg-emerald-50 text-emerald-700' : status === 'CANCELLED' ? 'bg-red-50 text-red-700' : 'bg-amber-50 text-amber-800'
const cancellable = (order: { paymentMethod: string; status: string }) =>
  order.paymentMethod === 'COD' && ['PENDING_INVENTORY', 'PAYMENT_PENDING'].includes(order.status)

function OrdersPage() {
  const { user } = useAuth()
  const queryClient = useQueryClient()
  const [selectedOrder, setSelectedOrder] = useState<{ id: string; label: string } | null>(null)
  const [reason, setReason] = useState('')
  const [dialogError, setDialogError] = useState('')
  const [successMessage, setSuccessMessage] = useState('')


  const query = useQuery({
    queryKey: ['orders', user?.userId, 0],
    enabled: Boolean(user?.userId),
    queryFn: () => orderService.getOrders(0, 20),
    refetchInterval: (state) => state.state.data?.content.some((order) => ['PENDING_INVENTORY', 'PAYMENT_PENDING', 'AWAITING_PAYMENT'].includes(order.status)) ? 5000 : false,
  })

  const cancelMutation = useMutation({
    mutationFn: ({ id, reason: cancellationReason }: { id: string; reason: string }) =>
      orderService.cancelOrder(id, cancellationReason),
    onSuccess: async (cancelledOrder) => {
      if (!user?.userId || authSession.get()?.userId !== user.userId) return
      setSelectedOrder(null)
      setReason('')
      setDialogError('')
      setSuccessMessage(`Order #${cancelledOrder.id} was cancelled successfully.`)
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['orders', user?.userId] }),
        queryClient.invalidateQueries({ queryKey: ['order', user?.userId, cancelledOrder.id] }),
      ])
    },
    onError: (error) => {
      if (!user?.userId || authSession.get()?.userId !== user.userId) return
      setDialogError(orderService.getErrorMessage(error))
    },
  })

  const openCancelDialog = (id: string) => {
    setSuccessMessage('')
    setDialogError('')
    setReason('')
    setSelectedOrder({ id, label: `#${id}` })
  }

  const submitCancellation = () => {
    const trimmedReason = reason.trim()
    if (!selectedOrder || trimmedReason.length < 3) {
      setDialogError('Please provide a cancellation reason (at least 3 characters).')
      return
    }
    if (trimmedReason.length > 300) {
      setDialogError('The cancellation reason must be 300 characters or fewer.')
      return
    }
    setDialogError('')
    cancelMutation.mutate({ id: selectedOrder.id, reason: trimmedReason })
  }

  return <div className="mx-auto min-h-[65vh] max-w-6xl px-5 py-10 sm:px-6 sm:py-14">
    <p className="eyebrow">Your account</p><h1 className="mt-3 text-3xl font-bold tracking-tight text-ink sm:text-4xl">My orders</h1><p className="mt-2 text-sm text-muted">Track order processing and review previous purchases.</p>
    {successMessage && <div role="status" className="mt-6 flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800"><CheckCircle2 size={17} />{successMessage}</div>}
    {query.isLoading && <div className="mt-8 rounded-2xl border border-line bg-white p-8 text-sm text-muted">Loading your orders…</div>}
    {query.isError && <div className="mt-8 rounded-2xl border border-red-200 bg-red-50 p-5 text-sm text-red-800">We couldn't load your orders. <button className="ml-2 inline-flex items-center gap-1 font-bold underline" onClick={() => void query.refetch()}><RefreshCw size={13} /> Try again</button></div>}
    {query.data && query.data.content.length === 0 && <div className="mt-8 rounded-2xl border border-line bg-white p-10 text-center"><Package className="mx-auto text-muted" size={32} /><h2 className="mt-4 text-lg font-bold text-ink">No orders yet</h2><p className="mt-2 text-sm text-muted">Your placed orders will appear here.</p><Link to="/products" className="mt-5 inline-flex rounded-xl bg-burgundy px-5 py-3 text-sm font-bold text-white">Explore products</Link></div>}
    <div className="mt-8 space-y-4">{query.data?.content.map((order) => <article key={order.id} className="rounded-2xl border border-line bg-white p-5 sm:p-6"><div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-start"><div><p className="text-xs font-semibold uppercase tracking-wider text-muted">Order placed {new Date(order.createdAt).toLocaleString('en-IN')}</p><h2 className="mt-2 break-all text-sm font-bold text-ink">#{order.id}</h2></div><span className={`w-fit rounded-full px-3 py-1.5 text-xs font-bold ${statusTone(order.status)}`}>{order.status.replaceAll('_', ' ')}</span></div><div className="mt-5 flex flex-col justify-between gap-3 border-t border-line pt-4 sm:flex-row sm:items-center"><div className="text-sm text-muted">{order.items.reduce((count, item) => count + item.quantity, 0)} items <span className="mx-2">·</span><strong className="text-ink">{money(order.totalAmount)}</strong><span className="mx-2">·</span>{order.paymentMethod === 'COD' ? 'Cash on Delivery' : order.paymentMethod}</div><div className="flex flex-wrap items-center gap-4"><Link to={`/orders/${encodeURIComponent(order.id)}`} className="inline-flex items-center gap-2 text-sm font-bold text-burgundy hover:text-ink">View order <ArrowRight size={15} /></Link>{cancellable(order) && <button type="button" onClick={() => openCancelDialog(order.id)} disabled={cancelMutation.isPending} className="inline-flex items-center gap-2 rounded-lg border border-red-200 px-3 py-2 text-sm font-semibold text-red-700 transition hover:bg-red-50 disabled:cursor-not-allowed disabled:opacity-50"><Ban size={14} /> Cancel order</button>}</div></div></article>)}</div>
    {query.data && query.data.totalPages > 1 && <p className="mt-5 text-xs text-muted">Showing the latest {query.data.content.length} orders. More history is available through pagination in a later update.</p>}

    {selectedOrder && <div className="fixed inset-0 z-[100] flex items-center justify-center bg-slate-950/60 p-4" onMouseDown={(event) => { if (event.target === event.currentTarget && !cancelMutation.isPending) setSelectedOrder(null) }}>
      <section role="dialog" aria-modal="true" aria-labelledby="cancel-order-title" className="w-full max-w-lg rounded-2xl border border-slate-200 bg-white p-6 shadow-2xl sm:p-7">
        <div className="flex items-start justify-between gap-4"><div><p className="text-xs font-bold uppercase tracking-[0.16em] text-red-600">Order cancellation</p><h2 id="cancel-order-title" className="mt-2 text-xl font-bold text-slate-900">Cancel {selectedOrder.label}?</h2></div><button type="button" aria-label="Close cancellation dialog" disabled={cancelMutation.isPending} onClick={() => setSelectedOrder(null)} className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 disabled:opacity-40"><X size={18} /></button></div>
        <p className="mt-3 text-sm leading-6 text-slate-600">This action cannot be undone. At this stage, cancellation is available only for Cash on Delivery orders that have not been confirmed.</p>
        <label htmlFor="cancellation-reason" className="mt-5 block text-sm font-semibold text-slate-800">Why are you cancelling?</label>
        <textarea id="cancellation-reason" value={reason} onChange={(event) => { setReason(event.target.value); if (dialogError) setDialogError('') }} maxLength={300} rows={4} placeholder="Tell us the reason for cancellation…" className="mt-2 w-full resize-y rounded-xl border border-slate-300 px-4 py-3 text-sm text-slate-900 outline-none transition placeholder:text-slate-400 focus:border-red-400 focus:ring-4 focus:ring-red-100" />
        <div className="mt-1 flex justify-between text-xs text-slate-500"><span>At least 3 characters required</span><span>{reason.length}/300</span></div>
        {dialogError && <p role="alert" className="mt-3 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{dialogError}</p>}
        <div className="mt-6 flex flex-col-reverse gap-3 sm:flex-row sm:justify-end"><button type="button" disabled={cancelMutation.isPending} onClick={() => setSelectedOrder(null)} className="rounded-xl border border-slate-300 px-5 py-3 text-sm font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50">Keep order</button><button type="button" disabled={cancelMutation.isPending || reason.trim().length < 3} onClick={submitCancellation} className="inline-flex items-center justify-center gap-2 rounded-xl bg-red-600 px-5 py-3 text-sm font-bold text-white hover:bg-red-700 disabled:cursor-not-allowed disabled:opacity-50">{cancelMutation.isPending ? <><RefreshCw size={15} className="animate-spin" /> Cancelling…</> : <><Ban size={15} /> Confirm cancellation</>}</button></div>
      </section>
    </div>}
  </div>
}
export default OrdersPage
