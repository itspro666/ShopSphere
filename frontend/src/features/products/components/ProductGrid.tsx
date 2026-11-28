import type { Product } from '../../../types/product'
import ProductCard from './ProductCard'

interface ProductGridProps {
  products: Product[]
}

function ProductGrid({ products }: ProductGridProps) {
  if (products.length === 0) {
    return (
      <div className="border border-line bg-paper px-6 py-20 text-center">
        <h3 className="font-display text-2xl text-ink">
          No products found
        </h3>

        <p className="mt-3 text-sm text-muted">
          Try another search or check back later for new arrivals.
        </p>
      </div>
    )
  }

  return (
    <div className="grid grid-cols-1 gap-6 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
      {products.map((product) => (
        <ProductCard key={product.id} product={product} />
      ))}
    </div>
  )
}

export default ProductGrid