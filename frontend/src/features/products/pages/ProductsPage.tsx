import { useMemo, useState } from 'react'
import type { FormEvent } from 'react'
import { useSearchParams } from 'react-router-dom'
import { Filter, LoaderCircle, Search, SlidersHorizontal, X } from 'lucide-react'
import { useProducts } from '../hooks/useProducts'
import { useCategories } from '../hooks/useCategories'
import ProductGrid from '../components/ProductGrid'
import type { ProductSort } from '../../../types/product'

const sortLabels: Record<ProductSort, string> = {
  featured: 'Featured',
  'price-asc': 'Price: low to high',
  'price-desc': 'Price: high to low',
  name: 'Name: A to Z',
}

function ProductsPage() {
  const [params, setParams] = useSearchParams()
  const category = params.get('category') ?? 'All'
  const searchQuery = params.get('q') ?? ''
  const [sort, setSort] = useState<ProductSort>('featured')
  const [inStockOnly, setInStockOnly] = useState(false)
  const [filtersOpen, setFiltersOpen] = useState(false)

  const { data: products, isLoading, isError, error, refetch } = useProducts({
    ...(searchQuery.trim() ? { q: searchQuery.trim() } : {}),
    ...(category !== 'All' ? { category } : {}),
  })
  const { data: categoryOptions = [], isLoading: categoriesLoading } = useCategories()
  const categories = ['All', ...categoryOptions]

  const visibleProducts = useMemo(() => {
    const filtered = (products ?? []).filter((product) => !inStockOnly || product.availableStock > 0)

    switch (sort) {
      case 'price-asc': return [...filtered].sort((a, b) => a.price - b.price)
      case 'price-desc': return [...filtered].sort((a, b) => b.price - a.price)
      case 'name': return [...filtered].sort((a, b) => a.name.localeCompare(b.name))
      default: return filtered
    }
  }, [products, inStockOnly, sort])

  function updateParam(key: string, value: string) {
    const next = new URLSearchParams(params)
    if (value && value !== 'All') next.set(key, value)
    else next.delete(key)
    setParams(next, { replace: true })
  }

  function handleSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const formData = new FormData(event.currentTarget)
    updateParam('q', String(formData.get('q') ?? '').trim())
  }

  function clearFilters() {
    setParams({}, { replace: true })
    setInStockOnly(false)
    setSort('featured')
  }

  const hasFilters = Boolean(searchQuery || category !== 'All' || inStockOnly)

  return (
    <div className="min-h-screen bg-ivory">
      <section className="catalogue-hero border-b border-line">
        <div className="mx-auto max-w-none px-5 py-12 sm:px-6 sm:py-16 lg:py-20">
          <p className="eyebrow">The ShopSphere marketplace</p>
          <div className="mt-4 flex flex-col justify-between gap-6 lg:flex-row lg:items-end">
            <div>
              <h1 className="max-w-3xl text-4xl font-semibold leading-tight tracking-tight text-ink sm:text-5xl lg:text-6xl">
                Good finds for <span className="font-display italic text-burgundy">every part</span> of life.
              </h1>
              <p className="mt-5 max-w-2xl text-sm leading-7 text-muted sm:text-base">
                Browse useful tech, everyday groceries, fashion, home essentials and more—all in one place.
              </p>
            </div>
            <div className="rounded-2xl border border-white/70 bg-white/70 px-5 py-4 shadow-sm backdrop-blur">
              <p className="text-2xl font-bold text-burgundy">{products?.length ?? '—'}</p>
              <p className="mt-1 text-xs font-medium text-muted">Products in this catalogue view</p>
            </div>
          </div>
        </div>
      </section>

      <section className="mx-auto max-w-none px-5 py-9 sm:px-6 sm:py-12">
        <div className="flex flex-col gap-4 xl:flex-row xl:items-center xl:justify-between">
          <form key={searchQuery} onSubmit={handleSearch} className="flex w-full max-w-2xl gap-2">
            <label className="relative min-w-0 flex-1">
              <span className="sr-only">Search products</span>
              <Search aria-hidden="true" size={18} className="absolute left-4 top-1/2 -translate-y-1/2 text-muted" />
              <input
                type="search"
                key={searchQuery}
                name="q"
                defaultValue={searchQuery}
                placeholder="Search phones, rice, headphones..."
                className="h-12 w-full rounded-xl border border-line bg-white pl-11 pr-4 text-sm outline-none transition placeholder:text-stone-400 focus:border-burgundy focus:ring-4 focus:ring-burgundy/10"
              />
            </label>
            <button type="submit" className="rounded-xl bg-burgundy px-5 text-sm font-semibold text-white transition hover:bg-ink">Search</button>
          </form>

          <div className="flex flex-wrap items-center gap-3">
            <button
              type="button"
              onClick={() => setFiltersOpen((open) => !open)}
              aria-expanded={filtersOpen}
              className="inline-flex h-11 items-center gap-2 rounded-xl border border-line bg-white px-4 text-sm font-semibold text-ink hover:border-burgundy"
            >
              <SlidersHorizontal size={16} /> Filters
            </button>
            <label className="flex h-11 items-center gap-2 rounded-xl border border-line bg-white px-3 text-sm text-muted">
              <span className="hidden sm:inline">Sort by</span>
              <select value={sort} onChange={(event) => setSort(event.target.value as ProductSort)} className="max-w-40 bg-transparent font-semibold text-ink outline-none">
                {Object.entries(sortLabels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
              </select>
            </label>
          </div>
        </div>

        <div className="mt-7 flex flex-wrap gap-2" aria-label="Product categories">
          {categories.map((item) => (
            <button
              key={item}
              type="button"
              onClick={() => updateParam('category', item)}
              aria-pressed={category === item}
              className={`rounded-full px-4 py-2 text-xs font-semibold transition ${category === item ? 'bg-ink text-white' : 'border border-line bg-white text-muted hover:border-burgundy hover:text-burgundy'}`}
            >
              {item === 'All' ? 'All products' : item}
            </button>
          ))}
          {categoriesLoading && <span className="self-center text-xs text-muted">Loading categories…</span>}
        </div>

        {filtersOpen && (
          <div className="mt-5 flex flex-wrap items-center gap-4 rounded-2xl border border-line bg-white p-5">
            <label className="inline-flex items-center gap-3 text-sm font-medium text-ink">
              <input type="checkbox" checked={inStockOnly} onChange={(event) => setInStockOnly(event.target.checked)} className="h-4 w-4 accent-[#6e2138]" />
              Show in-stock products only
            </label>
            <span className="text-xs text-muted">Availability is rechecked by the backend when an order is placed.</span>
            {hasFilters && <button type="button" onClick={clearFilters} className="inline-flex items-center gap-1 text-xs font-semibold text-burgundy hover:text-ink"><X size={14} /> Clear filters</button>}
          </div>
        )}

        <div className="mt-9 flex items-center justify-between border-b border-line pb-4">
          <div>
            <h2 className="text-xl font-bold tracking-tight text-ink">{category === 'All' ? 'Explore the catalogue' : category}</h2>
            <p className="mt-1 text-xs text-muted">{isLoading ? 'Loading products…' : `${visibleProducts.length} products shown`}</p>
          </div>
          {hasFilters && <button type="button" onClick={clearFilters} className="text-xs font-semibold text-burgundy hover:text-ink">Clear all</button>}
        </div>

        {isLoading && (
          <div className="flex flex-col items-center justify-center py-28 text-muted" role="status">
            <LoaderCircle size={34} className="animate-spin text-burgundy" />
            <p className="mt-4 text-sm">Loading the latest catalogue…</p>
          </div>
        )}

        {isError && !isLoading && (
          <div className="my-10 rounded-2xl border border-red-200 bg-white px-6 py-14 text-center">
            <h3 className="text-xl font-bold text-ink">We could not load the catalogue</h3>
            <p className="mx-auto mt-3 max-w-xl text-sm leading-6 text-muted">{error instanceof Error ? error.message : 'The product service is not responding.'}</p>
            <button type="button" onClick={() => refetch()} className="mt-6 rounded-xl bg-burgundy px-5 py-3 text-sm font-semibold text-white hover:bg-ink">Try again</button>
          </div>
        )}

        {!isLoading && !isError && (
          <div className="mt-7">
            {visibleProducts.length > 0 ? (
              <ProductGrid products={visibleProducts} />
            ) : (
              <div className="rounded-2xl border border-line bg-white px-6 py-20 text-center">
                <Filter size={28} className="mx-auto text-copper" />
                <h3 className="mt-4 text-xl font-bold text-ink">No matching products</h3>
                <p className="mt-2 text-sm text-muted">Try another search or clear the selected filters.</p>
                <button type="button" onClick={clearFilters} className="mt-5 rounded-xl border border-burgundy px-5 py-3 text-sm font-semibold text-burgundy hover:bg-burgundy hover:text-white">Reset catalogue</button>
              </div>
            )}
          </div>
        )}
        <p className="mt-10 text-center text-xs leading-5 text-muted">Prices and availability are confirmed again by the order service before an order is accepted.</p>
      </section>
    </div>
  )
}

export default ProductsPage
