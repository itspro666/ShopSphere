import { createBrowserRouter, Navigate } from 'react-router-dom'

import CustomerLayout from '../layouts/CustomerLayout'
import AdminLayout from '../layouts/AdminLayout'

import HomePage from '../../features/home/pages/HomePage'
import CategoryLandingPage from '../../features/home/pages/CategoryLandingPage'
import ProductsPage from '../../features/products/pages/ProductsPage'
import ProductDetailPage from '../../features/products/pages/ProductDetailPage'
import CartPage from '../../features/cart/pages/CartPage'
import CheckoutPage from '../../features/cart/pages/CheckoutPage'
import OrdersPage from '../../features/cart/pages/OrdersPage'
import OrderDetailPage from '../../features/cart/pages/OrderDetailPage'
import AccountPage from '../../features/account/pages/AccountPage'

import RegisterPage from '../../features/auth/pages/RegisterPage'
import LoginPage from '../../features/auth/pages/LoginPage'
import ForgotPasswordPage from '../../features/auth/pages/ForgotPasswordPage'
import OAuthCallbackPage from '../../features/auth/pages/OAuthCallbackPage'
import AdminMfaPage from '../../features/auth/pages/AdminMfaPage'

import ProtectedRoute from '../../features/auth/ProtectedRoute'
import AdminDashboardPage from '../../features/admin/pages/AdminDashboardPage'
import AdminProductsPage from '../../features/admin/pages/AdminProductsPage'
import AdminOrdersPage from '../../features/admin/pages/AdminOrdersPage'
import AdminInventoryPage from '../../features/admin/pages/AdminInventoryPage'
import AdminSecurityPage from '../../features/admin/pages/AdminSecurityPage'
import AdminModulePlaceholder from '../../features/admin/pages/AdminModulePlaceholder'
import AccountScopedPage from '../providers/AccountScopedPage'

export const router = createBrowserRouter([
  { path: '/admin-mfa', element: <AdminMfaPage /> },
  {
    path: '/',
    element: <CustomerLayout />,
    children: [
      { index: true, element: <HomePage /> },
      { path: 'electronics', element: <CategoryLandingPage category="electronics" /> },
      { path: 'fashion', element: <CategoryLandingPage category="fashion" /> },
      { path: 'groceries', element: <CategoryLandingPage category="groceries" /> },
      { path: 'home-kitchen', element: <CategoryLandingPage category="home-kitchen" /> },
      { path: 'category/:slug', element: <CategoryLandingPage /> },
      { path: 'products', element: <ProductsPage /> },
      { path: 'products/:id', element: <ProductDetailPage /> },
      { path: 'cart', element: <CartPage /> },
      { path: 'register', element: <RegisterPage /> },
      { path: 'login', element: <LoginPage /> },
      { path: 'forgot-password', element: <ForgotPasswordPage /> },
      { path: 'oauth/callback', element: <OAuthCallbackPage /> },
      {
        element: <ProtectedRoute />,
        children: [
          { path: 'orders', element: <AccountScopedPage><OrdersPage /></AccountScopedPage> },
          { path: 'orders/:id', element: <AccountScopedPage><OrderDetailPage /></AccountScopedPage> },
          { path: 'account', element: <AccountScopedPage><AccountPage /></AccountScopedPage> },
          { path: 'checkout', element: <AccountScopedPage><CheckoutPage /></AccountScopedPage> },
        ],
      },
    ],
  },
  {
    path: '/admin',
    element: <ProtectedRoute requiredRole="ADMIN" />,
    children: [
      {
        element: <AdminLayout />,
        children: [
          { index: true, element: <AdminDashboardPage /> },
          { path: 'products', element: <AdminProductsPage /> },
          { path: 'security', element: <AdminSecurityPage /> },
          { path: 'inventory', element: <AdminInventoryPage /> },
          { path: 'orders', element: <AdminOrdersPage /> },
          {
            path: 'users',
            element: (
              <AdminModulePlaceholder
                title="Customers"
                description="Customer account and support operations."
              />
            ),
          },
          {
            path: 'analytics',
            element: (
              <AdminModulePlaceholder
                title="Analytics"
                description="Commerce performance and business reporting."
              />
            ),
          },
          {
            path: 'settings',
            element: (
              <AdminModulePlaceholder
                title="Settings"
                description="Administration and platform configuration."
              />
            ),
          },
        ],
      },
    ],
  },
  { path: '*', element: <Navigate to="/" replace /> },
])
