import axios from 'axios'
import { api } from './axios'

export interface CartSnapshotItem {
  productId: string
  quantity: number
}

export interface DeliveryAddress {
  recipientName: string
  addressLine1: string
  addressLine2?: string
  city: string
  state: string
  postalCode: string
  country: 'India'
  landmark?: string
}

export interface OrderItem {
  productId: string
  productName: string
  quantity: number
  unitPrice: number
}

export interface OrderAddressView {
  recipientName: string
  phone: string
  addressLine1: string
  addressLine2?: string | null
  city: string
  state: string
  postalCode: string
  country: string
  landmark?: string | null
}

export interface OrderView {
  id: string
  status: string
  paymentMethod: string
  totalAmount: number
  currency: string
  providerOrderId?: string | null
  paymentKeyId?: string | null
  failureReason?: string | null
  cancellationReason?: string | null
  cancelledAt?: string | null
  createdAt: string
  items: OrderItem[]
  deliveryAddress?: OrderAddressView | null
}

export interface OrderHistoryPage {
  content: OrderView[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  last: boolean
}

export interface CheckoutRequest {
  paymentMethod: 'COD' | 'RAZORPAY'
  delivery: true
  deliveryAddress: DeliveryAddress
}

export const orderService = {
  async replaceCartSnapshot(items: CartSnapshotItem[]): Promise<Record<string, number>> {
    const response = await api.put<Record<string, number>>('/api/cart/snapshot', { items })
    return response.data
  },

  async checkout(request: CheckoutRequest, idempotencyKey: string): Promise<OrderView> {
    const response = await api.post<OrderView>('/api/orders/checkout', request, {
      headers: { 'Idempotency-Key': idempotencyKey },
    })
    return response.data
  },

  async getOrders(page = 0, size = 20): Promise<OrderHistoryPage> {
    const response = await api.get<OrderHistoryPage>('/api/orders', { params: { page, size } })
    return response.data
  },

  async getOrder(id: string): Promise<OrderView> {
    const response = await api.get<OrderView>(`/api/orders/${encodeURIComponent(id)}`)
    return response.data
  },

  async cancelOrder(id: string, reason: string): Promise<OrderView> {
    const response = await api.post<OrderView>(`/api/orders/${encodeURIComponent(id)}/cancel`, { reason })
    return response.data
  },

  getErrorMessage(error: unknown): string {
    if (axios.isAxiosError<{ message?: string; error?: string }>(error)) {
      const message = error.response?.data?.message ?? error.response?.data?.error
      if (typeof message === 'string' && message.trim()) return message
      if (error.response?.status === 401 || error.response?.status === 403) {
        return 'Your session may have expired. Sign in again and retry.'
      }
      if (error.response?.status === 404) return 'This order could not be found.'
      if (error.response?.status === 409) return 'This order can no longer be cancelled.'
    }
    return 'We could not cancel this order. Please refresh your orders and try again.'
  },
}
