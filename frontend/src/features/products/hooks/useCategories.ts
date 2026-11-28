import { useQuery } from '@tanstack/react-query'
import { productService } from '../../../services/api/productService'

export function useCategories() {
  return useQuery({
    queryKey: ['product-categories'],
    queryFn: () => productService.getCategories(),
    staleTime: 60_000,
  })
}
