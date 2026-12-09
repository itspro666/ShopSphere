import { useCallback, useEffect, useState } from 'react'
import { AlertCircle, ChevronLeft, ChevronRight, Eye, Package, RefreshCw, ShieldCheck } from 'lucide-react'
import { adminService, type AdminOrder, type AdminOrderPage } from '../../../services/api/adminService'

const money = (value: number, currency: string) => new Intl.NumberFormat('en-IN', {
  style: 'currency', currency: currency || 'INR', maximumFractionDigits: 2,
}).format(value)

const statusLabel: Record<string, string> = {
  PENDING_INVENTORY: 'CHECKING INVENTORY',
  PAYMENT_PENDING: 'PAYMENT PENDING',
  AWAITING_PAYMENT: 'AWAITING PAYMENT',
  CONFIRMED: 'CONFIRMED',
  CANCELLED: 'CANCELLED',
}

function AdminOrdersPage() {
  const [data, setData] = useState<AdminOrderPage | null>(null)
  const [selected, setSelected] = useState<AdminOrder | null>(null)
  const [page, setPage] = useState(0)
  const [status, setStatus] = useState('')
  const [paymentMethod, setPaymentMethod] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      setData(await adminService.getOrders(page, 20, {
        status: status || undefined,
        paymentMethod: paymentMethod || undefined,
      }))
    } catch {
      setError('Could not load orders. Confirm your ADMIN session and the Order Service health.')
    } finally {
      setLoading(false)
    }
  }, [page, status, paymentMethod])

  useEffect(() => {
    const timer = window.setTimeout(() => { void load() }, 0)
    return () => window.clearTimeout(timer)
  }, [load])

  return (
    <div>
      <div className="admin-page-head">
        <div>
          <div className="admin-kicker"><Package size={13} /> ORDER OPERATIONS <span style={{ color: '#53627a' }}>/</span> 03</div>
          <h1 className="admin-page-title">Orders, with context.</h1>
          <p className="admin-page-subtitle">Read-only operational visibility into customer orders and payment lifecycle state.</p>
        </div>
        <button className="admin-secondary-btn" onClick={() => void load()} disabled={loading}><RefreshCw size={13} className={loading ? 'animate-spin' : ''} /> Refresh</button>
      </div>

      {error && <div className="admin-result error" role="alert"><AlertCircle size={14} style={{ verticalAlign: 'middle', marginRight: 7 }} />{error}</div>}
      <section className="admin-panel">
        <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'end', gap: 12, marginBottom: 16 }}>
          <label style={{ display: 'grid', gap: 6, color: '#a9b9cb', fontSize: 12 }}>
            ORDER STATUS
            <select aria-label="Filter orders by status" value={status} onChange={(event) => { setStatus(event.target.value); setPage(0) }}
              style={{ minWidth: 190, padding: '9px 10px', borderRadius: 8, border: '1px solid #2a3b52', background: '#101b2b', color: '#e5edf7' }}>
              <option value="">All statuses</option>
              <option value="PENDING_INVENTORY">Checking inventory</option>
              <option value="PAYMENT_PENDING">Payment pending</option>
              <option value="AWAITING_PAYMENT">Awaiting payment</option>
              <option value="CONFIRMED">Confirmed</option>
              <option value="CANCELLED">Cancelled</option>
            </select>
          </label>
          <label style={{ display: 'grid', gap: 6, color: '#a9b9cb', fontSize: 12 }}>
            PAYMENT METHOD
            <select aria-label="Filter orders by payment method" value={paymentMethod} onChange={(event) => { setPaymentMethod(event.target.value); setPage(0) }}
              style={{ minWidth: 160, padding: '9px 10px', borderRadius: 8, border: '1px solid #2a3b52', background: '#101b2b', color: '#e5edf7' }}>
              <option value="">All methods</option>
              <option value="COD">Cash on delivery</option>
              <option value="RAZORPAY">Razorpay</option>
            </select>
          </label>
          {(status || paymentMethod) && <button className="admin-secondary-btn" onClick={() => { setStatus(''); setPaymentMethod(''); setPage(0) }}>Clear filters</button>}
        </div>
        <div className="admin-panel-head">
          <div><div className="admin-panel-title">Order queue</div><div className="admin-panel-caption">{data ? `${data.totalElements.toLocaleString('en-IN')} records · newest first` : 'Live records from order-service'}</div></div>
          <span className="admin-stock-pill ok"><ShieldCheck size={12} /> READ-ONLY</span>
        </div>
        {loading ? <div className="admin-loading">Loading order records…</div>
          : !data?.content.length ? <div className="admin-empty">No orders have been recorded yet.</div>
            : <div className="admin-table-wrap"><table className="admin-table">
              <thead><tr><th>ORDER</th><th>CUSTOMER</th><th>STATUS</th><th>PAYMENT</th><th>TOTAL</th><th>CREATED</th><th>ACTION</th></tr></thead>
              <tbody>{data.content.map((order) => <tr key={order.id}>
                <td><strong>{order.id.slice(0, 12)}</strong><small style={{ display: 'block', color: '#8291a8', marginTop: 4 }}>{order.items.length} line item{order.items.length === 1 ? '' : 's'}</small></td>
                <td>{order.userEmail ?? order.userId ?? 'Account unavailable'}</td>
                <td><span className={`admin-stock-pill${order.status === 'CANCELLED' ? ' low' : ' ok'}`}>{statusLabel[order.status] ?? order.status.replaceAll('_', ' ')}</span></td>
                <td>{order.paymentMethod}</td>
                <td>{money(order.totalAmount, order.currency)}</td>
                <td>{new Date(order.createdAt).toLocaleString('en-IN')}</td>
                <td><button className="admin-secondary-btn" aria-label={`View order ${order.id}`} onClick={() => setSelected(order)} style={{ padding: '6px 8px' }}><Eye size={13} /></button></td>
              </tr>)}</tbody>
            </table></div>}
        {data && <div className="admin-pagination"><span>Showing {data.content.length} of {data.totalElements.toLocaleString('en-IN')} orders</span><div style={{ display: 'flex', alignItems: 'center', gap: 8 }}><span>Page {data.totalPages === 0 ? 0 : data.page + 1} / {data.totalPages}</span><button disabled={page <= 0} onClick={() => setPage((value) => Math.max(0, value - 1))}><ChevronLeft size={13} /></button><button disabled={data.page + 1 >= data.totalPages} onClick={() => setPage((value) => value + 1)}><ChevronRight size={13} /></button></div></div>}
      </section>

      {selected && <div onMouseDown={(event) => { if (event.target === event.currentTarget) setSelected(null) }} style={{ position: 'fixed', inset: 0, zIndex: 1000, display: 'grid', placeItems: 'center', padding: 20, background: 'rgba(3, 8, 18, .76)' }}>
        <section role="dialog" aria-modal="true" aria-labelledby="admin-order-title" style={{ width: 'min(100%, 620px)', maxHeight: '90vh', overflowY: 'auto', background: '#101b2b', color: '#e5edf7', border: '1px solid #2a3b52', borderRadius: 16, padding: 24 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', gap: 12 }}><div><div className="admin-kicker">ORDER DETAIL</div><h2 id="admin-order-title" style={{ marginTop: 7 }}>{selected.id}</h2></div><button className="admin-secondary-btn" onClick={() => setSelected(null)}>Close</button></div>
          <div style={{ marginTop: 20, display: 'grid', gap: 12, color: '#a9b9cb', fontSize: 13 }}>
            <p><strong style={{ color: '#e5edf7' }}>Customer:</strong> {selected.userEmail ?? selected.userId ?? 'Unavailable'}</p>
            <p><strong style={{ color: '#e5edf7' }}>Status:</strong> {statusLabel[selected.status] ?? selected.status}</p>
            <p><strong style={{ color: '#e5edf7' }}>Payment:</strong> {selected.paymentMethod} · {money(selected.totalAmount, selected.currency)}</p>
            {selected.failureReason && <p style={{ color: '#ffb0b7' }}><strong>Failure:</strong> {selected.failureReason}</p>}
            {selected.cancellationReason && <p style={{ color: '#ffb0b7' }}><strong>Cancellation:</strong> {selected.cancellationReason}</p>}
            <div><strong style={{ color: '#e5edf7' }}>Items</strong>{selected.items.map((item) => <div key={item.productId} style={{ display: 'flex', justifyContent: 'space-between', gap: 12, padding: '9px 0', borderBottom: '1px solid #2a3b52' }}><span>{item.productName} × {item.quantity}</span><span>{money(item.unitPrice * item.quantity, selected.currency)}</span></div>)}</div>
            {selected.deliveryAddress && <div><strong style={{ color: '#e5edf7' }}>Delivery snapshot</strong><p style={{ marginTop: 8, lineHeight: 1.7 }}>{selected.deliveryAddress.recipientName}<br />{selected.deliveryAddress.phone}<br />{selected.deliveryAddress.addressLine1}{selected.deliveryAddress.addressLine2 ? `, ${selected.deliveryAddress.addressLine2}` : ''}<br />{selected.deliveryAddress.city}, {selected.deliveryAddress.state} {selected.deliveryAddress.postalCode}<br />{selected.deliveryAddress.country}</p></div>}
          </div>
        </section>
      </div>}
    </div>
  )
}

export default AdminOrdersPage
