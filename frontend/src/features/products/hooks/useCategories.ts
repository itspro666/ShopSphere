import { useQuery } from '@tanstack/react-query'
import { productService } from '../../../services/api/productService'

export function useCategories() {
  return useQuery({
    queryKey: ['product-categories'],
    queryFn: async () => {
      const categories = await productService.getCategories()
      const seen = new Set<string>()
      return categories.filter((category) => {
        const key = category.trim().toLocaleLowerCase()
        if (!key || seen.has(key)) return false
        seen.add(key)
        return true
      })
    },
    staleTime: 60_000,
  })
}
