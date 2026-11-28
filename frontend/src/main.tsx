import React from 'react'
import ReactDOM from 'react-dom/client'
import { RouterProvider } from 'react-router-dom'

import { router } from './app/router/AppRouter'
import { QueryProvider } from './app/providers/QueryProvider'
import { AuthProvider } from './features/auth/AuthContext'
import IdentityScopedCartProvider from './app/providers/IdentityScopedCartProvider'

import './index.css'
import './App.css'
import './features/auth/auth.css'

ReactDOM.createRoot(
    document.getElementById('root')!,
).render(
    <React.StrictMode>
        <QueryProvider>
            <AuthProvider>
                <IdentityScopedCartProvider>
                    <RouterProvider router={router} />
                </IdentityScopedCartProvider>
            </AuthProvider>
        </QueryProvider>
    </React.StrictMode>,
)