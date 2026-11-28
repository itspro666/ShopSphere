import { useState } from 'react'
import { ArrowLeft, CheckCircle2, Minus, Plus, ShieldCheck, ShoppingBag, Truck } from 'lucide-react'
import { Link, useParams } from 'react-router-dom'
import { useProduct } from '../hooks/useProduct'
import { useCart } from '../../cart/CartContext'
import ProductArtwork from '../components/ProductArtwork'

const formatPrice = (value: number) => new Intl.NumberFormat('en-IN', {
  style: 'currency', currency: 'INR', maximumFractionDigits: 0,
}).format(value)

function ProductDetailPage() {
  const { id } = useParams()
  const { data: product, isLoading, isError, refetch } = useProduct(id)
  const { addItem, isReady } = useCart()
  const [quantity, setQuantity] = useState(1)
  const [added, setAdded] = useState(false)
  const [addFailed, setAddFailed] = useState(false)

  if (isLoading) return <div className="mx-auto flex min-h-[55vh] max-w-none items-center justify-center px-6 text-sm text-muted">Loading product details…</div>
  if (isError || !product) {
    return (
      <div className="mx-auto flex min-h-[55vh] max-w-none flex-col items-center justify-center px-6 text-center">
        <h1 className="text-2xl font-bold text-ink">Product not found</h1>
        <p className="mt-2 text-sm text-muted">This product may have been removed or is temporarily unavailable.</p>
        <button type="button" onClick={() => refetch()} className="mt-5 rounded-xl border border-line bg-white px-5 py-3 text-sm font-semibold">Try again</button>
        <Link to="/products" className="mt-3 text-sm font-semibold text-burgundy">Back to shop</Link>
      </div>
    )
  }

  const inStock = product.availableStock > 0
  const quantityLimit = Math.max(1, Math.min(product.availableStock, 25))

  async function handleAdd() {
    setAddFailed(false)
    const saved = await addItem(product, quantity)
    if (!saved) {
      setAddFailed(true)
      window.setTimeout(() => setAddFailed(false), 2400)
      return
    }
    setAdded(true)
    window.setTimeout(() => setAdded(false), 1600)
  }

  return (
    <div className="min-h-screen bg-ivory">
      <div className="mx-auto max-w-none px-5 py-7 sm:px-6">
        <Link to="/products" className="inline-flex items-center gap-2 text-sm font-semibold text-muted transition hover:text-burgundy"><ArrowLeft size={16} /> Back to all products</Link>
        <div className="mt-7 grid gap-9 lg:grid-cols-[1.05fr_0.95fr] lg:gap-16">
          <div className="overflow-hidden rounded-3xl border border-line bg-white p-3 shadow-sm">
            <ProductArtwork product={product} className="aspect-square w-full rounded-2xl" />
          </div>

          <div className="flex flex-col justify-center py-2">
            <div className="flex flex-wrap items-center gap-2">
              <span className="rounded-full bg-burgundy/10 px-3 py-1.5 text-[11px] font-bold uppercase tracking-wider text-burgundy">{product.category}</span>
              <span className="text-[11px] text-muted">SKU: {product.sku}</span>
            </div>
            <h1 className="mt-5 text-3xl font-bold leading-tight tracking-tight text-ink sm:text-4xl">{product.name}</h1>
            <p className="mt-5 text-3xl font-bold tracking-tight text-burgundy">{formatPrice(product.price)}</p>
            <div className={`mt-4 inline-flex items-center gap-2 text-sm font-semibold ${inStock ? 'text-emerald-700' : 'text-red-700'}`}>
              <span className={`h-2 w-2 rounded-full ${inStock ? 'bg-emerald-500' : 'bg-red-500'}`} />
              {inStock ? `${product.availableStock} available` : 'Currently out of stock'}
            </div>
            <div className="mt-7 border-y border-line py-6">
              <h2 className="text-sm font-bold text-ink">Product details</h2>
              <p className="mt-3 whitespace-pre-line text-sm leading-7 text-muted">{product.description || 'Product details will be updated by the ShopSphere catalogue team.'}</p>
            </div>

            <div className="mt-6 flex flex-wrap items-center gap-3">
              <div className="inline-flex h-12 items-center rounded-xl border border-line bg-white">
                <button type="button" aria-label="Decrease quantity" disabled={quantity <= 1} onClick={() => setQuantity((value) => Math.max(1, value - 1))} className="grid h-12 w-11 place-items-center text-muted hover:text-ink disabled:opacity-30"><Minus size={16} /></button>
                <span className="w-9 text-center text-sm font-bold" aria-live="polite">{quantity}</span>
                <button type="button" aria-label="Increase quantity" disabled={!inStock || quantity >= quantityLimit} onClick={() => setQuantity((value) => Math.min(quantityLimit, value + 1))} className="grid h-12 w-11 place-items-center text-muted hover:text-ink disabled:opacity-30"><Plus size={16} /></button>
              </div>
              <button type="button" disabled={!inStock || !isReady} onClick={handleAdd} className="inline-flex h-12 flex-1 items-center justify-center gap-2 rounded-xl bg-burgundy px-6 text-sm font-bold text-white transition hover:bg-ink disabled:cursor-not-allowed disabled:bg-stone-300">
                {added ? <CheckCircle2 size={17} /> : <ShoppingBag size={17} />}
                {!isReady ? 'Loading cart…' : addFailed ? 'Could not save' : added ? 'Added to cart' : 'Add to cart'}
              </button>
            </div>
            {addFailed && <p role="alert" className="mt-3 text-xs text-red-700">ShopSphere could not confirm this cart update. Open your cart and retry synchronization.</p>}

            <div className="mt-7 grid gap-3 sm:grid-cols-2">
              <div className="flex items-start gap-3 rounded-xl bg-white p-4"><ShieldCheck size={18} className="mt-0.5 shrink-0 text-burgundy" /><div><p className="text-xs font-bold text-ink">Protected account</p><p className="mt-1 text-[11px] leading-5 text-muted">Checkout is tied to your ShopSphere account.</p></div></div>
              <div className="flex items-start gap-3 rounded-xl bg-white p-4"><Truck size={18} className="mt-0.5 shrink-0 text-burgundy" /><div><p className="text-xs font-bold text-ink">Delivery verification</p><p className="mt-1 text-[11px] leading-5 text-muted">A verified phone number is required for delivery orders.</p></div></div>
            </div>
          </div>
        </div>
      </div>
    </div>
  )
}

export default ProductDetailPage
