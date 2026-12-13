import { useQuery } from '@tanstack/react-query'
import { productService } from '../../../services/api/productService'
import type { ProductSearchParams } from '../../../types/product'

function uniqueProducts(products: Awaited<ReturnType<typeof productService.getProducts>>) {
  const seen = new Set<string>()
  return products.filter((product) => {
    const key = product.sku?.trim().toLocaleLowerCase() || product.id
    if (seen.has(key)) return false
    seen.add(key)
    return true
  })
}

export function useProducts(params?: ProductSearchParams) {
  return useQuery({
    queryKey: ['products', params],
    queryFn: async () => uniqueProducts(await productService.getProducts(params)),
    staleTime: 60 * 1000,
  })
}
