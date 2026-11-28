import { useQuery } from '@tanstack/react-query'
import { productService } from '../../../services/api/productService'

export function useProduct(id: string | undefined) {
  return useQuery({
    queryKey: ['product', id],
    queryFn: () => productService.getProductById(id as string),
    enabled: Boolean(id),
    staleTime: 60_000,
    retry: 1,
  })
}
