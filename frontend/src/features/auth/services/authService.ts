import { api } from '../../../services/api/axios'

import type {
    RegisterRequest,
    VerifyEmailRequest,
    LoginRequest,
    ForgotPasswordRequest,
    ResetPasswordRequest,
    ChangePasswordRequest,
    AuthResponse,
    LoginResult,
    AdminMfaTicketRequest,
    AdminMfaCodeRequest,
    AdminMfaEnrollmentStart,
    AdminMfaCompletion,
    AdminMfaRecoveryCodes,
    AdminMfaReplacementStartRequest,
    AdminMfaReplacementTicket,
    AdminMfaOperatorRecoveryCreateRequest,
    AdminMfaOperatorRecoveryApprovalRequest,
    AdminMfaOperatorRecoveryView,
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
    ): Promise<LoginResult> {
        const response = await api.post<LoginResult>(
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

    async exchangeOAuthCode(request: OAuthExchangeRequest): Promise<LoginResult> {
        const response = await api.post<LoginResult>('/api/auth/oauth/exchange', request)
        return response.data
    },

    async startAdminMfaEnrollment(request: AdminMfaTicketRequest): Promise<AdminMfaEnrollmentStart> {
        const response = await api.post<AdminMfaEnrollmentStart>('/api/auth/admin-mfa/enroll/start', request)
        return response.data
    },

    async confirmAdminMfaEnrollment(request: AdminMfaCodeRequest): Promise<AdminMfaCompletion> {
        const response = await api.post<AdminMfaCompletion>('/api/auth/admin-mfa/enroll/confirm', request)
        return response.data
    },

    async completeAdminMfaChallenge(request: AdminMfaCodeRequest): Promise<AdminMfaCompletion> {
        const response = await api.post<AdminMfaCompletion>('/api/auth/admin-mfa/challenge', request)
        return response.data
    },

    async beginAdminAuthenticatorReplacement(request: AdminMfaReplacementStartRequest): Promise<AdminMfaReplacementTicket> {
        const response = await api.post<AdminMfaReplacementTicket>(
            '/api/auth/admin-mfa/replacement/start', request,
        )
        return response.data
    },

    async startAdminAuthenticatorReplacement(request: AdminMfaTicketRequest): Promise<AdminMfaEnrollmentStart> {
        const response = await api.post<AdminMfaEnrollmentStart>(
            '/api/auth/admin-mfa/replacement/enroll/start', request,
        )
        return response.data
    },

    async confirmAdminAuthenticatorReplacement(request: AdminMfaCodeRequest): Promise<AdminMfaCompletion> {
        const response = await api.post<AdminMfaCompletion>(
            '/api/auth/admin-mfa/replacement/confirm', request,
        )
        return response.data
    },

    async createAdminOperatorRecoveryRequest(request: AdminMfaOperatorRecoveryCreateRequest): Promise<AdminMfaOperatorRecoveryView> {
        const response = await api.post<AdminMfaOperatorRecoveryView>('/api/auth/admin-mfa/operator-recovery/requests', request)
        return response.data
    },
    async listAdminOperatorRecoveryRequests(): Promise<AdminMfaOperatorRecoveryView[]> {
        const response = await api.get<AdminMfaOperatorRecoveryView[]>('/api/auth/admin-mfa/operator-recovery/requests')
        return response.data
    },
    async approveAdminOperatorRecoveryRequest(id: string, request: AdminMfaOperatorRecoveryApprovalRequest): Promise<AdminMfaOperatorRecoveryView> {
        const response = await api.post<AdminMfaOperatorRecoveryView>(`/api/auth/admin-mfa/operator-recovery/requests/${id}/approve`, request)
        return response.data
    },
    async cancelAdminOperatorRecoveryRequest(id: string): Promise<AdminMfaOperatorRecoveryView> {
        const response = await api.post<AdminMfaOperatorRecoveryView>(`/api/auth/admin-mfa/operator-recovery/requests/${id}/cancel`)
        return response.data
    },
    async regenerateAdminRecoveryCodes(): Promise<AdminMfaRecoveryCodes> {
        const response = await api.post<AdminMfaRecoveryCodes>('/api/auth/admin-mfa/recovery-codes/regenerate')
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