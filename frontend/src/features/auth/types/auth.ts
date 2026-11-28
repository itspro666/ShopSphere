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
