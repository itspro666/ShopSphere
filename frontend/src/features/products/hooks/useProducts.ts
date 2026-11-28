import { useQuery } from '@tanstack/react-query'
import { productService } from '../../../services/api/productService'
import type { ProductSearchParams } from '../../../types/product'

export function useProducts(params?: ProductSearchParams) {
  return useQuery({
    queryKey: ['products', params],
    queryFn: () => productService.getProducts(params),
    staleTime: 60 * 1000,
  })
}