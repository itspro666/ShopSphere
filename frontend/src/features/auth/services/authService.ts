import { api } from '../../../services/api/axios'

import type {
    RegisterRequest,
    VerifyEmailRequest,
    LoginRequest,
    ForgotPasswordRequest,
    ResetPasswordRequest,
    ChangePasswordRequest,
    AuthResponse,
    ApiMessage,
    OAuthProviderAvailability,
    OAuthExchangeRequest,
} from '../types/auth'

export const authService = {
    async register(
        request: RegisterRequest,
    ): Promise<ApiMessage> {
        const response = await api.post<ApiMessage>(
            '/api/auth/register/request-otp',
            request,
        )

        return response.data
    },

    async verifyEmail(
        request: VerifyEmailRequest,
    ): Promise<AuthResponse> {
        const response = await api.post<AuthResponse>(
            '/api/auth/register/verify-otp',
            request,
        )

        return response.data
    },

    async login(
        request: LoginRequest,
    ): Promise<AuthResponse> {
        const response = await api.post<AuthResponse>(
            '/api/auth/login',
            request,
        )

        return response.data
    },

    async requestPasswordReset(
        request: ForgotPasswordRequest,
    ): Promise<ApiMessage> {
        const response = await api.post<ApiMessage>(
            '/api/auth/password/forgot/request-otp',
            request,
        )

        return response.data
    },

    async resetPassword(
        request: ResetPasswordRequest,
    ): Promise<ApiMessage> {
        const response = await api.post<ApiMessage>(
            '/api/auth/password/forgot/reset',
            request,
        )

        return response.data
    },

    async oauthProviders(): Promise<OAuthProviderAvailability> {
        const response = await api.get<OAuthProviderAvailability>('/api/auth/oauth/providers')
        return response.data
    },

    async exchangeOAuthCode(request: OAuthExchangeRequest): Promise<AuthResponse> {
        const response = await api.post<AuthResponse>('/api/auth/oauth/exchange', request)
        return response.data
    },

    async changePassword(
        request: ChangePasswordRequest,
    ): Promise<ApiMessage> {
        const response = await api.post<ApiMessage>(
            '/api/auth/password/change',
            request,
        )

        return response.data
    },
}