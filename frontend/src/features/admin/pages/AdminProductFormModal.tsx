import { useState, type CSSProperties, type FormEvent } from 'react'
import axios from 'axios'
import { AlertCircle, Package, Save, X } from 'lucide-react'
import {
  adminService,
  type AdminProduct,
  type CreateAdminProductRequest,
  type UpdateAdminProductRequest,
} from '../../../services/api/adminService'

interface Props {
  product: AdminProduct | null
  onClose: () => void
  onSaved: (product: AdminProduct) => void
}

function apiMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    const data: unknown = error.response?.data
    if (data && typeof data === 'object' && 'message' in data
      && typeof (data as { message?: unknown }).message === 'string') {
      return (data as { message: string }).message
    }
  }
  return 'The product could not be saved. Check the service connection and try again.'
}

const fieldStyle: CSSProperties = {
  width: '100%',
  marginTop: 6,
  padding: '10px 11px',
  border: '1px solid var(--admin-line)',
  borderRadius: 7,
  background: 'rgba(5,10,18,.55)',
  color: '#eaf1fb',
  fontSize: 12,
  outline: 'none',
}

const labelStyle: CSSProperties = { display: 'block', color: '#9aabc0', fontSize: 10, fontWeight: 700 }

export default function AdminProductFormModal({ product, onClose, onSaved }: Props) {
  const [sku, setSku] = useState(product?.sku ?? '')
  const [name, setName] = useState(product?.name ?? '')
  const [description, setDescription] = useState(product?.description ?? '')
  const [category, setCategory] = useState(product?.category ?? '')
  const [price, setPrice] = useState(product ? String(product.price) : '')
  const [stock, setStock] = useState('0')
  const [imageUrl, setImageUrl] = useState(product?.imageUrl ?? '')
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setSaving(true)
    setError('')

    const common = {
      sku: sku.trim(),
      name: name.trim(),
      description: description.trim() || null,
      category: category.trim(),
      price: Number(price),
      imageUrl: imageUrl.trim() || null,
    }

    if (imageUrl.trim() && !/^https:\/\//i.test(imageUrl.trim())) {
      setError('Product image URLs must use HTTPS.')
      setSaving(false)
      return
    }

    try {
      let saved: AdminProduct
      if (product) {
        const payload: UpdateAdminProductRequest = common
        saved = await adminService.updateProduct(product.id, payload)
      } else {
        const payload: CreateAdminProductRequest = { ...common, stock: Number(stock) }
        saved = await adminService.createProduct(payload)
      }
      onSaved(saved)
    } catch (caught) {
      setError(apiMessage(caught))
    } finally {
      setSaving(false)
    }
  }

  return (
    <div
      role="presentation"
      onMouseDown={(event) => { if (event.target === event.currentTarget && !saving) onClose() }}
      style={{ position: 'fixed', inset: 0, zIndex: 50, display: 'grid', placeItems: 'center', padding: 16, background: 'rgba(2,7,14,.78)', backdropFilter: 'blur(8px)' }}
    >
      <section role="dialog" aria-modal="true" aria-labelledby="product-form-title" className="admin-panel" style={{ width: 'min(100%, 650px)', maxHeight: '92vh', overflowY: 'auto', boxShadow: '0 25px 90px rgba(0,0,0,.48)' }}>
        <div className="admin-panel-head">
          <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <div className="admin-stat-icon"><Package size={16} /></div>
            <div>
              <div className="admin-panel-title" id="product-form-title">{product ? 'Edit product' : 'Add product'}</div>
              <div className="admin-panel-caption">{product ? 'Update catalogue details. Inventory is managed separately.' : 'Create a product in the ShopSphere catalogue.'}</div>
            </div>
          </div>
          <button type="button" aria-label="Close" onClick={onClose} disabled={saving} style={{ color: '#8fa0b6' }}><X size={18} /></button>
        </div>

        <form onSubmit={(event) => void submit(event)} className="admin-panel-body">
          {error && <div className="admin-result error" role="alert"><AlertCircle size={14} style={{ verticalAlign: 'middle', marginRight: 7 }} />{error}</div>}
          <div className="admin-product-form-grid">
            <label style={labelStyle}>SKU *<input required maxLength={60} value={sku} onChange={(event) => setSku(event.target.value)} style={fieldStyle} /></label>
            <label style={labelStyle}>Product name *<input required maxLength={160} value={name} onChange={(event) => setName(event.target.value)} style={fieldStyle} /></label>
            <label style={labelStyle}>Category *<input required maxLength={80} value={category} onChange={(event) => setCategory(event.target.value)} style={fieldStyle} placeholder="e.g. Electronics" /></label>
            <label style={labelStyle}>Price (INR) *<input required type="number" min="0.01" step="0.01" value={price} onChange={(event) => setPrice(event.target.value)} style={fieldStyle} /></label>
            {!product && <label style={labelStyle}>Initial stock *<input required type="number" min="0" max="1000000" step="1" value={stock} onChange={(event) => setStock(event.target.value)} style={fieldStyle} /></label>}
            <label style={labelStyle}>Image URL (HTTPS)<input type="url" maxLength={2048} value={imageUrl} onChange={(event) => setImageUrl(event.target.value)} style={fieldStyle} placeholder="https://..." /></label>
          </div>
          <label style={{ ...labelStyle, marginTop: 14 }}>Description<textarea maxLength={2000} rows={4} value={description} onChange={(event) => setDescription(event.target.value)} style={{ ...fieldStyle, resize: 'vertical' }} /></label>
          {product && <p style={{ marginTop: 12, color: '#7789a1', fontSize: 10, lineHeight: 1.6 }}>Available stock ({product.availableStock}) is not editable here. Use inventory operations so quantity changes can be tracked and audited.</p>}
          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 9, marginTop: 20 }}>
            <button type="button" className="admin-secondary-btn" onClick={onClose} disabled={saving}>Cancel</button>
            <button type="submit" className="admin-primary-btn" disabled={saving}>
              <Save size={14} /> {saving ? 'Saving…' : product ? 'Save changes' : 'Create product'}
            </button>
          </div>
        </form>
      </section>
    </div>
  )
}
