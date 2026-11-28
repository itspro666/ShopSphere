import { api } from './axios'

export interface CartSnapshotItem {
  productId: string
  quantity: number
}

export type CartSnapshot = Record<string, number>

/** Authenticated cart operations backed by the Order Service Redis cart. */
export const cartService = {
  async getCart(): Promise<CartSnapshot> {
    const response = await api.get<CartSnapshot>('/api/cart')
    return response.data
  },

  async replaceSnapshot(items: CartSnapshotItem[]): Promise<CartSnapshot> {
    const response = await api.put<CartSnapshot>('/api/cart/snapshot', { items })
    return response.data
  },

  async removeItem(productId: string): Promise<CartSnapshot> {
    const response = await api.delete<CartSnapshot>(`/api/cart/items/${encodeURIComponent(productId)}`)
    return response.data
  },

  getErrorMessage(error: unknown): string {
    if (typeof error === 'object' && error !== null && 'response' in error) {
      const response = (error as { response?: { status?: number; data?: { message?: string; error?: string } } }).response
      const message = response?.data?.message ?? response?.data?.error
      if (typeof message === 'string' && message.trim()) return message
      if (response?.status === 401 || response?.status === 403) {
        return 'Your session expired. Sign in again to load your account cart.'
      }
    }
    return error instanceof Error && error.message
      ? error.message
      : 'ShopSphere could not synchronize your cart. Check your connection and retry.'
  },
}
