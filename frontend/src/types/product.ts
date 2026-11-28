export interface Product {
  id: string
  sku: string
  name: string
  description: string
  category: string
  price: number
  availableStock: number
  imageUrl?: string | null
}

export interface ProductSearchParams {
  q?: string
  category?: string
}

export type ProductSort = 'featured' | 'price-asc' | 'price-desc' | 'name'
