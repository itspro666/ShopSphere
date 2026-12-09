import { api } from './axios'

export interface PaymentVerificationRequest {
  orderId: string
  razorpayOrderId: string
  razorpayPaymentId: string
  razorpaySignature: string
}

export interface PaymentMode {
  provider: 'MOCK' | 'RAZORPAY' | string
  warning: string
}

export const paymentService = {
  async getMode(): Promise<PaymentMode> {
    const response = await api.get<PaymentMode>('/api/payments/mode')
    return response.data
  },
  async verify(request: PaymentVerificationRequest): Promise<Record<string, unknown>> {
    const response = await api.post<Record<string, unknown>>('/api/payments/verify', request)
    return response.data
  },
}
