import axios from 'axios'
import { api } from './axios'
import type { AuthResponse } from '../../features/auth/types/auth'

export interface UserProfile {
  id: string
  name: string
  email: string
  phone: string | null
  emailVerified: boolean
  phoneVerified: boolean
  role: string
}

interface ApiMessage { message: string }

export const accountProfileQueryKey = (userId: string) =>
  ['account', 'profile', userId] as const

export const phoneVerificationService = {
  async getProfile(): Promise<UserProfile> {
    const response = await api.get<UserProfile>('/api/users/me')
    return response.data
  },

  async requestPhoneOtp(phone: string): Promise<ApiMessage> {
    const response = await api.post<ApiMessage>('/api/auth/phone/request-otp', { phone })
    return response.data
  },

  async verifyPhoneOtp(otp: string): Promise<AuthResponse> {
    const response = await api.post<AuthResponse>('/api/auth/phone/verify-otp', { otp })
    return response.data
  },

  getErrorMessage(error: unknown, fallback: string): string {
    if (axios.isAxiosError<{ message?: string; error?: string }>(error)) {
      const message = error.response?.data?.message ?? error.response?.data?.error
      if (typeof message === 'string' && message.trim()) return message
      if (error.response?.status === 429) return 'Please wait before requesting another code.'
    }
    return error instanceof Error && error.message ? error.message : fallback
  },
}
