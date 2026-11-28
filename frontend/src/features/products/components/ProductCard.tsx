import { useState } from 'react'
import { ArrowUpRight, Check, Plus } from 'lucide-react'
import { Link } from 'react-router-dom'
import type { Product } from '../../../types/product'
import { useCart } from '../../cart/CartContext'
import ProductArtwork from './ProductArtwork'

interface ProductCardProps {
  product: Product
}

const formatPrice = (value: number) => new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  maximumFractionDigits: 0,
}).format(value)

function ProductCard({ product }: ProductCardProps) {
  const isInStock = product.availableStock > 0
  const { addItem, isReady } = useCart()
  const [added, setAdded] = useState(false)
  const [addFailed, setAddFailed] = useState(false)

  async function handleAdd() {
    setAddFailed(false)
    const saved = await addItem(product)
    if (!saved) {
      setAddFailed(true)
      window.setTimeout(() => setAddFailed(false), 2400)
      return
    }
    setAdded(true)
    window.setTimeout(() => setAdded(false), 1400)
  }

  return (
    <article className="product-card group flex h-full flex-col overflow-hidden rounded-2xl border border-line bg-white">
      <Link to={`/products/${encodeURIComponent(product.id)}`} className="relative block">
        <ProductArtwork product={product} className="aspect-[4/3] w-full" />
        <span className="absolute left-3 top-3 rounded-full border border-white/70 bg-white/90 px-3 py-1 text-[11px] font-semibold text-ink shadow-sm backdrop-blur">
          {product.category}
        </span>
        {!isInStock && (
          <span className="absolute bottom-3 left-3 rounded-full bg-ink/90 px-3 py-1 text-[11px] font-semibold text-white">
            Out of stock
          </span>
        )}
      </Link>

      <div className="flex flex-1 flex-col p-4 sm:p-5">
        <p className="text-[10px] font-semibold uppercase tracking-[0.16em] text-muted">{product.sku}</p>
        <Link to={`/products/${encodeURIComponent(product.id)}`} className="mt-2 line-clamp-2 min-h-12 font-semibold leading-6 text-ink transition hover:text-burgundy">
          {product.name}
        </Link>
        <div className="mt-4 flex items-end justify-between gap-3">
          <span className="text-lg font-bold tracking-tight text-ink">{formatPrice(product.price)}</span>
          <span className={`text-[11px] font-medium ${isInStock ? 'text-emerald-700' : 'text-red-700'}`}>
            {isInStock ? `${product.availableStock} in stock` : 'Unavailable'}
          </span>
        </div>
        <div className="mt-4 grid grid-cols-[1fr_auto] gap-2">
          <button
            type="button"
            onClick={handleAdd}
            disabled={!isInStock || !isReady}
            className="inline-flex items-center justify-center gap-2 rounded-xl bg-burgundy px-3 py-3 text-xs font-semibold text-white transition hover:bg-ink disabled:cursor-not-allowed disabled:bg-stone-300"
          >
            {added ? <Check size={15} /> : <Plus size={15} />}
            {!isReady ? 'Loading cart…' : addFailed ? 'Could not save' : added ? 'Added' : 'Add to cart'}
          </button>
          {addFailed && <p role="alert" className="col-span-2 text-xs text-red-700">ShopSphere could not confirm this cart update. Open your cart and retry synchronization.</p>}
          <Link
            to={`/products/${encodeURIComponent(product.id)}`}
            aria-label={`View ${product.name}`}
            className="inline-flex items-center justify-center rounded-xl border border-line px-3 text-ink transition hover:border-burgundy hover:text-burgundy"
          >
            <ArrowUpRight size={17} />
          </Link>
        </div>
      </div>
    </article>
  )
}

export default ProductCard
