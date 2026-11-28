import axios from 'axios'
import { authSession } from '../../features/auth/services/authSession'

export const api = axios.create({
  // Use Vite proxy: /api → http://localhost:8080
  baseURL: '',
  headers: {
    'Content-Type': 'application/json',
    Accept: 'application/json',
  },
  timeout: 20000,
})

// Attach JWT automatically to authenticated requests.
api.interceptors.request.use(
    (config) => {
      const token = authSession.getToken()

      if (token) {
        config.headers.Authorization = `Bearer ${token}`
      }

      return config
    },
)

// Handle API errors consistently.
api.interceptors.response.use(
    (response) => response,
    (error) => {
      if (axios.isAxiosError(error)) {
        // Never log response bodies: authentication and profile responses may contain
        // personal data or credentials. Keep diagnostics to non-sensitive metadata.
        console.error('ShopSphere API Error:', {
          method: error.config?.method,
          url: error.config?.url,
          status: error.response?.status,
          code: error.code,
        })
      }

      return Promise.reject(error)
    },
)