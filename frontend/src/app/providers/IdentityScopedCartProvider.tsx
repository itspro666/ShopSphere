import { type ReactNode } from 'react'
import { useAuth } from '../../features/auth/AuthContext'
import { CartProvider } from '../../features/cart/CartContext'

/** Gives each authenticated identity (and guest) an isolated cart provider instance. */
export default function IdentityScopedCartProvider({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  return <CartProvider key={user?.userId ?? 'guest'}>{children}</CartProvider>
}
