import React, { type ReactNode } from 'react'
import { useAuth } from '../../features/auth/AuthContext'

/** Remounts account-specific page state when the authenticated identity changes. */
export default function AccountScopedPage({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  return <React.Fragment key={user?.userId ?? 'anonymous'}>{children}</React.Fragment>
}
