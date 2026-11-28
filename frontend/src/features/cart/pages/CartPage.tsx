import { useMemo } from 'react'
import { Link } from 'react-router-dom'
import { ArrowRight, Minus, Plus, ShoppingBag, Trash2 } from 'lucide-react'
import { useQueries } from '@tanstack/react-query'
import { productService } from '../../../services/api/productService'
import { useCart } from '../CartContext'
import { useAuth } from '../../auth/AuthContext'
import ProductArtwork from '../../products/components/ProductArtwork'

const formatPrice = (value: number) => new Intl.NumberFormat('en-IN', {
  style: 'currency', currency: 'INR', maximumFractionDigits: 0,
}).format(value)

function CartPage() {
  const { lines, itemCount, setQuantity, removeItem, isReady, isSyncing, syncError, cartError, retrySync } = useCart()
  const { isAuthenticated } = useAuth()
  const productQueries = useQueries({
    queries: lines.map((line) => ({
      queryKey: ['product', line.product.id],
      queryFn: () => productService.getProductById(line.product.id),
      staleTime: 30_000,
      retry: 1,
    })),
  })

  const currentLines = useMemo(() => lines.map((line, index) => ({
    ...line,
    currentProduct: productQueries[index]?.data ?? line.product,
    unavailable: Boolean(productQueries[index]?.isError),
    refreshing: Boolean(productQueries[index]?.isPending),
  })), [lines, productQueries])

  const subtotal = currentLines.reduce((sum, line) => sum + line.currentProduct.price * line.quantity, 0)
  const inventoryChanged = currentLines.some((line) => line.quantity > line.currentProduct.availableStock || line.unavailable)
  const refreshing = productQueries.some((query) => query.isPending)

  if (!isReady) {
    return (
      <section className="mx-auto flex min-h-[55vh] max-w-2xl flex-col items-center justify-center px-6 text-center">
        <p className="text-lg font-bold text-ink">Loading your ShopSphere cart</p>
        <p className="mt-2 text-sm text-muted">We are retrieving your account cart from the Order Service.</p>
        {syncError && <div role="alert" className="mt-5 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">{syncError}</div>}
        <button type="button" onClick={retrySync} className="mt-5 rounded-xl bg-burgundy px-5 py-3 text-sm font-bold text-white">Retry cart loading</button>
      </section>
    )
  }

  if (lines.length === 0) {
    return (
      <div className="mx-auto flex min-h-[62vh] max-w-none flex-col items-center justify-center px-6 text-center">
        <div className="grid h-20 w-20 place-items-center rounded-full bg-burgundy/10 text-burgundy"><ShoppingBag size={32} /></div>
        <h1 className="mt-6 text-3xl font-bold tracking-tight text-ink">Your cart is taking a break</h1>
        <p className="mt-3 max-w-md text-sm leading-6 text-muted">Find something useful for your day and add it here. {isAuthenticated ? 'Your account cart is stored by ShopSphere.' : 'Your guest cart is saved in this browser.'}</p>
        {isAuthenticated && syncError && <div role="alert" className="mt-5 flex flex-col items-center gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800"><span>ShopSphere has not confirmed the latest cart update. {syncError}</span><button type="button" onClick={retrySync} disabled={isSyncing} className="font-bold underline disabled:opacity-50">Retry synchronization</button></div>}
        <Link to="/products" className="mt-7 inline-flex items-center gap-2 rounded-xl bg-burgundy px-6 py-3 text-sm font-bold text-white hover:bg-ink">Explore products <ArrowRight size={16} /></Link>
      </div>
    )
  }

  return (
    <div className="mx-auto min-h-[65vh] max-w-none px-5 py-10 sm:px-6 sm:py-14">
      <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-end">
        <div>
          <p className="eyebrow">Your selection</p>
          <h1 className="mt-3 text-3xl font-bold tracking-tight text-ink sm:text-4xl">Shopping cart</h1>
          <p className="mt-2 text-sm text-muted">{itemCount} {itemCount === 1 ? 'item' : 'items'} in your cart</p>
        </div>
        <Link to="/products" className="text-sm font-semibold text-burgundy hover:text-ink">Continue shopping</Link>
      </div>

      {isAuthenticated && (
        <div className="mt-5 space-y-2">
          {syncError ? (
            <div role="alert" className="flex flex-col gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800 sm:flex-row sm:items-center sm:justify-between">
              <span>Your cart is visible locally, but the server did not confirm the latest change. {syncError}</span>
              <button type="button" onClick={retrySync} disabled={isSyncing} className="shrink-0 font-bold underline disabled:opacity-50">Retry synchronization</button>
            </div>
          ) : isSyncing ? (
            <p role="status" className="text-xs text-muted">Synchronizing your cart with your ShopSphere account…</p>
          ) : (
            <p role="status" className="text-xs text-emerald-700">Your cart is synchronized with your ShopSphere account.</p>
          )}
          {cartError && <p role="alert" className="text-xs font-medium text-red-700">{cartError}</p>}
        </div>
      )}

      <div className="mt-9 grid items-start gap-7 lg:grid-cols-[1fr_340px]">
        <div className="space-y-4">
          {currentLines.map(({ product, currentProduct, quantity, unavailable, refreshing: lineRefreshing }) => (
            <article key={product.id} className="grid gap-4 rounded-2xl border border-line bg-white p-4 sm:grid-cols-[132px_1fr] sm:p-5">
              <Link to={`/products/${encodeURIComponent(product.id)}`} className="block overflow-hidden rounded-xl"><ProductArtwork product={currentProduct} className="aspect-square w-full" /></Link>
              <div className="flex min-w-0 flex-col justify-between gap-4">
                <div className="flex items-start justify-between gap-4">
                  <div className="min-w-0"><p className="text-[10px] font-bold uppercase tracking-widest text-muted">{currentProduct.category}</p><Link to={`/products/${encodeURIComponent(product.id)}`} className="mt-1 block font-bold text-ink hover:text-burgundy">{currentProduct.name}</Link><p className="mt-1 text-xs text-muted">SKU: {currentProduct.sku}</p></div>
                  <button type="button" onClick={() => removeItem(product.id)} aria-label={`Remove ${product.name}`} className="rounded-lg p-2 text-muted hover:bg-red-50 hover:text-red-700"><Trash2 size={17} /></button>
                </div>
                <div className="flex flex-wrap items-end justify-between gap-4">
                  <div className="inline-flex h-10 items-center rounded-lg border border-line"><button type="button" disabled={quantity <= 1} onClick={() => setQuantity(product.id, quantity - 1)} aria-label="Decrease quantity" className="grid h-9 w-9 place-items-center text-muted disabled:opacity-30"><Minus size={14} /></button><span className="w-8 text-center text-sm font-bold">{quantity}</span><button type="button" disabled={quantity >= Math.min(25, currentProduct.availableStock)} onClick={() => setQuantity(product.id, quantity + 1)} aria-label="Increase quantity" className="grid h-9 w-9 place-items-center text-muted disabled:opacity-30"><Plus size={14} /></button></div>
                  <div className="text-right"><p className="text-lg font-bold text-ink">{formatPrice(currentProduct.price * quantity)}</p><p className="text-[11px] text-muted">{formatPrice(currentProduct.price)} each</p></div>
                </div>
                {(unavailable || (!lineRefreshing && quantity > currentProduct.availableStock)) && <p className="rounded-lg bg-red-50 px-3 py-2 text-xs font-medium text-red-700">{unavailable ? 'This product could not be revalidated. Remove it or try again later.' : `Only ${currentProduct.availableStock} currently available. Reduce the quantity to continue.`}</p>}
              </div>
            </article>
          ))}
        </div>

        <aside className="rounded-2xl border border-line bg-white p-5 sm:p-6 lg:sticky lg:top-28">
          <h2 className="text-lg font-bold text-ink">Order summary</h2>
          <div className="mt-5 flex justify-between text-sm text-muted"><span>Subtotal ({itemCount} items)</span><span className="font-semibold text-ink">{formatPrice(subtotal)}</span></div>
          <div className="mt-3 flex justify-between text-sm text-muted"><span>Delivery</span><span className="font-medium text-ink">Calculated at checkout</span></div>
          <div className="my-5 border-t border-line" />
          <div className="flex justify-between"><span className="font-semibold text-ink">Estimated total</span><span className="text-xl font-bold text-burgundy">{formatPrice(subtotal)}</span></div>
          <p className="mt-2 text-[11px] leading-5 text-muted">Final prices, inventory and delivery eligibility must be confirmed by the backend before an order is accepted.</p>
          <Link to={isAuthenticated ? '/checkout' : '/login'} state={!isAuthenticated ? { returnTo: '/checkout' } : undefined} aria-disabled={!isReady || isSyncing || Boolean(syncError) || refreshing || inventoryChanged} className={`mt-6 flex w-full items-center justify-center gap-2 rounded-xl px-4 py-3.5 text-sm font-bold text-white ${!isReady || isSyncing || syncError || refreshing || inventoryChanged ? 'pointer-events-none bg-stone-300' : 'bg-burgundy hover:bg-ink'}`}>Continue to checkout <ArrowRight size={16} /></Link>
          {!isAuthenticated && <p className="mt-3 text-center text-xs text-muted">You'll need to sign in before placing an order.</p>}
          {isSyncing && <p className="mt-3 text-center text-xs text-muted">Saving cart changes to your account…</p>}
          {refreshing && <p className="mt-3 text-center text-xs text-muted">Refreshing product availability…</p>}
          {inventoryChanged && <p className="mt-3 text-xs font-medium text-red-700">Please resolve the unavailable or changed-stock items before checkout.</p>}
          <div className="mt-5 rounded-xl bg-ivory p-4"><p className="text-xs font-bold text-ink">Secure order processing</p><p className="mt-1 text-[11px] leading-5 text-muted">Delivery phone verification, address validation, current prices and stock are checked by ShopSphere before an order is accepted.</p></div>
        </aside>
      </div>
    </div>
  )
}

export default CartPage
