import { api } from './axios'
import type { Product, ProductSearchParams } from '../../types/product'

export const productService = {
  async getProducts(params?: ProductSearchParams): Promise<Product[]> {
    const response = await api.get<Product[]>('/api/products', {
      params,
    })

    return response.data
  },

  async getCategories(): Promise<string[]> {
    const response = await api.get<string[]>('/api/products/categories')
    return response.data
  },

  async getProductById(id: string): Promise<Product> {
    const response = await api.get<Product>(
      `/api/products/${encodeURIComponent(id)}`,
    )

    return response.data
  },
}