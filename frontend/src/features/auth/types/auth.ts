export interface RegisterRequest {
    name: string
    email: string
    password: string
    phone?: string
}

export interface EmailOtpRequest {
    email: string
}

export interface VerifyEmailRequest {
    email: string
    otp: string
}

export interface LoginRequest {
    email: string
    password: string
}

export interface ForgotPasswordRequest {
    email: string
}

export interface ResetPasswordRequest {
    email: string
    otp: string
    newPassword: string
}

export interface ChangePasswordRequest {
    currentPassword: string
    newPassword: string
}

export interface AuthResponse {
    accessToken: string
    tokenType: string
    expiresIn: number
    userId: string
    email: string
    phoneVerified: boolean
    role: string
}

export interface ApiMessage {
    message: string
}
export interface OAuthProviderAvailability {
    google: boolean
    facebook: boolean
}

export interface OAuthExchangeRequest {
    code: string
}


export type LoginResultStatus =
    | 'AUTHENTICATED'
    | 'ADMIN_MFA_REQUIRED'
    | 'ADMIN_MFA_ENROLLMENT_REQUIRED'

export interface LoginResult {
    status: LoginResultStatus
    auth: AuthResponse | null
    mfaTicket: string | null
    ticketExpiresInSeconds: number
}

export interface AdminMfaTicketRequest {
    ticket: string
}

export interface AdminMfaReplacementStartRequest {
    currentCode: string
}

export interface AdminMfaReplacementTicket {
    ticket: string
    mode: 'REPLACEMENT'
}

export interface AdminMfaCodeRequest extends AdminMfaTicketRequest {
    code: string
}

export interface AdminMfaEnrollmentStart {
    secret: string
    otpauthUri: string
    qrCodeSvg: string
    expiresInSeconds: number
}

export interface AdminMfaCompletion {
    auth: AuthResponse
    recoveryCodes: string[]
    recoveryCodeUsed: boolean
}

export interface AdminMfaRecoveryCodes {
    recoveryCodes: string[]
}

export interface AdminMfaOperatorRecoveryCreateRequest {
    targetUserId: string
    caseReference: string
    reason: string
    currentCode: string
}
export interface AdminMfaOperatorRecoveryApprovalRequest { currentCode: string }
export interface AdminMfaOperatorRecoveryView {
    id: string
    targetUserId: string
    requesterUserId: string
    approverUserId: string | null
    caseReference: string
    reason: string
    status: string
    createdAt: string
    expiresAt: string
    approvedAt: string | null
}
