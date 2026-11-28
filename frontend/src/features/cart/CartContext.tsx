import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react'
import type { ReactNode } from 'react'
import type { Product } from '../../types/product'
import { productService } from '../../services/api/productService'
import { cartService, type CartSnapshotItem } from '../../services/api/cartService'
import { authSession } from '../auth/services/authSession'
import { useAuth } from '../auth/AuthContext'

const CART_STORAGE_PREFIX = 'shopsphere_cart_v2'
const CART_BACKEND_INITIALIZED_PREFIX = 'shopsphere_cart_backend_initialized_v1'
const CART_PENDING_SYNC_PREFIX = 'shopsphere_cart_pending_sync_v1'
const MAX_QUANTITY_PER_PRODUCT = 25
const MAX_DISTINCT_PRODUCTS = 20

export interface CartLine {
  product: Product
  quantity: number
}

interface CartContextValue {
  lines: CartLine[]
  itemCount: number
  subtotal: number
  isReady: boolean
  isSyncing: boolean
  syncError: string | null
  cartError: string | null
  addItem: (product: Product, quantity?: number) => Promise<boolean>
  setQuantity: (productId: string, quantity: number) => void
  removeItem: (productId: string) => void
  clearCart: () => void
  retrySync: () => void
}

interface CartState {
  scope: string
  lines: CartLine[]
}

const CartContext = createContext<CartContextValue | undefined>(undefined)

function getCartScope(userId: string | undefined): string {
  return userId ? `user:${encodeURIComponent(userId)}` : 'guest'
}

function getCartStorageKey(scope: string): string {
  return `${CART_STORAGE_PREFIX}:${scope}`
}

function getBackendInitializedKey(userId: string): string {
  return `${CART_BACKEND_INITIALIZED_PREFIX}:${encodeURIComponent(userId)}`
}

function getPendingSyncKey(userId: string): string {
  return `${CART_PENDING_SYNC_PREFIX}:${encodeURIComponent(userId)}`
}

function readStorageFlag(key: string): boolean {
  try {
    return localStorage.getItem(key) === '1'
  } catch {
    return false
  }
}

function writeStorageFlag(key: string, enabled: boolean): void {
  try {
    if (enabled) localStorage.setItem(key, '1')
    else localStorage.removeItem(key)
  } catch {
    // Browser storage is a cache; the authenticated server cart remains authoritative.
  }
}

function readCart(storageKey: string): CartLine[] {
  try {
    const raw = localStorage.getItem(storageKey)
    if (!raw) return []
    const value: unknown = JSON.parse(raw)
    if (!Array.isArray(value)) return []

    return value.filter((entry): entry is CartLine => {
      if (!entry || typeof entry !== 'object') return false
      const candidate = entry as Partial<CartLine>
      return Boolean(
        candidate.product &&
        typeof candidate.product.id === 'string' &&
        typeof candidate.product.name === 'string' &&
        Number.isFinite(candidate.product.price) &&
        Number.isInteger(candidate.quantity) &&
        (candidate.quantity ?? 0) > 0 &&
        (candidate.quantity ?? 0) <= MAX_QUANTITY_PER_PRODUCT,
      )
    })
  } catch {
    return []
  }
}

function saveCart(storageKey: string, lines: CartLine[]): void {
  try {
    localStorage.setItem(storageKey, JSON.stringify(lines))
  } catch {
    // Browser storage is a cache only; authenticated persistence is handled by Order Service.
  }
}

function isCurrentSession(userId: string, accessToken: string): boolean {
  const current = authSession.get()
  return Boolean(
    current &&
    authSession.isAuthenticated() &&
    current.userId === userId &&
    current.accessToken === accessToken,
  )
}

function toSnapshot(lines: CartLine[]): CartSnapshotItem[] {
  return lines.map(({ product, quantity }) => ({ productId: product.id, quantity }))
}

function unavailableProduct(id: string, cached?: Product): Product {
  return cached ?? {
    id,
    sku: 'UNAVAILABLE',
    name: 'Product currently unavailable',
    description: '',
    category: 'Unavailable',
    price: 0,
    availableStock: 0,
  }
}

export function CartProvider({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  const userId = user?.userId
  const scope = getCartScope(userId)
  const storageKey = getCartStorageKey(scope)
  const [cartState, setCartState] = useState<CartState>(() => ({
    scope,
    lines: readCart(storageKey),
  }))
  const [isReady, setIsReady] = useState(!userId)
  const [isSyncing, setIsSyncing] = useState(false)
  const [syncError, setSyncError] = useState<string | null>(null)
  const [cartError, setCartError] = useState<string | null>(null)

  const linesRef = useRef<CartLine[]>(cartState.lines)
  const syncQueueRef = useRef<Promise<void>>(Promise.resolve())
  const syncSequenceRef = useRef(0)
  const pendingSyncOperationsRef = useRef(0)
  const hydrationSequenceRef = useRef(0)

  const enqueueBackendSnapshot = useCallback((nextLines: CartLine[]): Promise<boolean> => {
    if (!userId) return Promise.resolve(true)

    const sequence = ++syncSequenceRef.current
    const items = toSnapshot(nextLines)
    const startingSession = authSession.get()

    pendingSyncOperationsRef.current += 1
    setIsSyncing(true)
    setSyncError(null)

    const operation = async () => {
      if (
        !startingSession ||
        startingSession.userId !== userId ||
        !isCurrentSession(userId, startingSession.accessToken)
      ) {
        throw new Error('Your account session changed. Sign in again before changing your cart.')
      }
      if (items.length > MAX_DISTINCT_PRODUCTS) {
        throw new Error(`Your cart can contain at most ${MAX_DISTINCT_PRODUCTS} different products.`)
      }

      // PUT is a complete, atomic snapshot. An empty list is supported by the
      // Order Service so removing the final cart item also persists server-side.
      await cartService.replaceSnapshot(items)
      if (!isCurrentSession(userId, startingSession.accessToken)) {
        throw new Error('Your account session changed while ShopSphere was saving your cart.')
      }

      writeStorageFlag(getBackendInitializedKey(userId), true)
      if (sequence === syncSequenceRef.current) {
        writeStorageFlag(getPendingSyncKey(userId), false)
        setSyncError(null)
      }
    }

    return new Promise((resolve) => {
      syncQueueRef.current = syncQueueRef.current
        .catch(() => undefined)
        .then(operation)
        .then(() => {
          resolve(true)
        })
        .catch((error: unknown) => {
          if (sequence === syncSequenceRef.current) {
            setSyncError(cartService.getErrorMessage(error))
          }
          resolve(false)
        })
        .finally(() => {
          pendingSyncOperationsRef.current = Math.max(0, pendingSyncOperationsRef.current - 1)
          if (pendingSyncOperationsRef.current === 0) setIsSyncing(false)
        })
    })
  }, [userId])

  const hydrateAccountCart = useCallback(async () => {
    if (!userId) {
      setIsReady(true)
      return
    }

    const hydrationSequence = ++hydrationSequenceRef.current
    const startingSession = authSession.get()
    if (!startingSession || startingSession.userId !== userId) {
      setSyncError('Your account session is not available. Sign in again to load your cart.')
      setIsReady(false)
      return
    }

    setIsReady(false)
    setSyncError(null)
    setIsSyncing(true)

    try {
      const cachedLines = readCart(storageKey)
      const cachedById = new Map<string, Product>(
        cachedLines.map((line) => [line.product.id, line.product]),
      )
      let remoteCart = await cartService.getCart()
      if (!isCurrentSession(userId, startingSession.accessToken)) return

      const migrationKey = getBackendInitializedKey(userId)
      const pendingSyncKey = getPendingSyncKey(userId)
      const alreadyInitialized = readStorageFlag(migrationKey)
      const hasPendingChanges = readStorageFlag(pendingSyncKey)
      const firstLoginMigration =
        !alreadyInitialized && Object.keys(remoteCart).length === 0 && cachedLines.length > 0
      const needsSnapshotSync = hasPendingChanges || firstLoginMigration
      let localSyncFailed = false

      if (needsSnapshotSync) {
        try {
          if (cachedLines.length > MAX_DISTINCT_PRODUCTS) {
            throw new Error(`The saved cart has more than ${MAX_DISTINCT_PRODUCTS} different products. Remove some items and retry synchronization.`)
          }
          // Preserve pending account-cart edits across reloads and migrate only
          // this account's legacy cache. Guest cart data is never merged.
          writeStorageFlag(pendingSyncKey, true)
          remoteCart = await cartService.replaceSnapshot(toSnapshot(cachedLines))
          if (!isCurrentSession(userId, startingSession.accessToken)) return
          writeStorageFlag(migrationKey, true)
          writeStorageFlag(pendingSyncKey, false)
        } catch (migrationError) {
          localSyncFailed = true
          setSyncError(cartService.getErrorMessage(migrationError))
        }
      } else if (!alreadyInitialized) {
        writeStorageFlag(migrationKey, true)
      }

      const cartEntries = Object.entries(remoteCart)
      const hydratedLines = await Promise.all(cartEntries.map(async ([productId, quantity]) => {
        try {
          const product = await productService.getProductById(productId)
          return { product, quantity }
        } catch {
          return { product: unavailableProduct(productId, cachedById.get(productId)), quantity }
        }
      }))
      if (!isCurrentSession(userId, startingSession.accessToken)) return

      const displayLines = localSyncFailed ? cachedLines : hydratedLines
      linesRef.current = displayLines
      setCartState({ scope, lines: displayLines })
      saveCart(storageKey, displayLines)
      setIsReady(true)
    } catch (error) {
      if (
        hydrationSequence === hydrationSequenceRef.current &&
        isCurrentSession(userId, startingSession.accessToken)
      ) {
        setSyncError(cartService.getErrorMessage(error))
        setIsReady(false)
      }
    } finally {
      if (
        hydrationSequence === hydrationSequenceRef.current &&
        pendingSyncOperationsRef.current === 0
      ) {
        setIsSyncing(false)
      }
    }
  }, [scope, storageKey, userId])

  useEffect(() => {
    // IdentityScopedCartProvider remounts this provider for guest/account changes.
    // Guest readiness is initialized from !userId; authenticated identities hydrate
    // from Order Service after this provider instance mounts.
    if (!userId) return

    // Defer hydration until after the effect has completed.
    let cancelled = false

    queueMicrotask(() => {
      if (!cancelled) {
        void hydrateAccountCart()
      }
    })

    return () => {
      cancelled = true
    }
  }, [hydrateAccountCart, userId])

  useEffect(() => {
    if (cartState.scope === scope) saveCart(storageKey, cartState.lines)
  }, [cartState, scope, storageKey])

  useEffect(() => {
    let refreshTimer: number | undefined
    const handleStorage = (event: StorageEvent) => {
      if (event.key !== storageKey) return
      if (!userId) {
        const lines = readCart(storageKey)
        linesRef.current = lines
        setCartState({ scope, lines })
        return
      }
      // Another tab writes its local cache before its request completes. Debounce
      // the reload so this tab reads the committed server snapshot, not an old one.
      if (refreshTimer !== undefined) window.clearTimeout(refreshTimer)
      refreshTimer = window.setTimeout(() => void hydrateAccountCart(), 800)
    }
    window.addEventListener('storage', handleStorage)
    return () => {
      if (refreshTimer !== undefined) window.clearTimeout(refreshTimer)
      window.removeEventListener('storage', handleStorage)
    }
  }, [hydrateAccountCart, scope, storageKey, userId])

  const commitLines = useCallback((nextLines: CartLine[], syncBackend = true): Promise<boolean> => {
    linesRef.current = nextLines
    setCartState({ scope, lines: nextLines })
    saveCart(storageKey, nextLines)
    if (userId && syncBackend) {
      writeStorageFlag(getPendingSyncKey(userId), true)
      return enqueueBackendSnapshot(nextLines)
    }
    if (userId) {
      // Checkout's transactional Order Service flow has already cleared the
      // exact Redis cart revision; do not issue a second, racing clear request.
      writeStorageFlag(getPendingSyncKey(userId), false)
    }
    return Promise.resolve(true)
  }, [enqueueBackendSnapshot, scope, storageKey, userId])

  const addItem = useCallback(async (product: Product, quantity = 1): Promise<boolean> => {
    if (!isReady || !Number.isInteger(quantity) || quantity < 1) return false
    const current = linesRef.current
    const existing = current.find((line) => line.product.id === product.id)
    if (!existing && current.length >= MAX_DISTINCT_PRODUCTS) {
      setCartError(`Your cart can contain at most ${MAX_DISTINCT_PRODUCTS} different products.`)
      return false
    }
    const quantityLimit = Math.min(product.availableStock, MAX_QUANTITY_PER_PRODUCT)
    if (quantityLimit < 1 || (existing && existing.quantity >= quantityLimit)) return false
    const nextQuantity = Math.min(quantityLimit, (existing?.quantity ?? 0) + quantity)
    if (nextQuantity < 1) return false
    const nextLines = existing
      ? current.map((line) => line.product.id === product.id ? { product, quantity: nextQuantity } : line)
      : [...current, { product, quantity: nextQuantity }]
    setCartError(null)
    return commitLines(nextLines)
  }, [commitLines, isReady])

  const setQuantity = useCallback((productId: string, quantity: number) => {
    if (!Number.isFinite(quantity)) return
    const normalizedQuantity = Math.floor(quantity)
    const current = linesRef.current
    const nextLines = normalizedQuantity <= 0
      ? current.filter((line) => line.product.id !== productId)
      : current.map((line) => {
        if (line.product.id !== productId) return line
        return {
          ...line,
          quantity: Math.min(MAX_QUANTITY_PER_PRODUCT, line.product.availableStock, normalizedQuantity),
        }
      })
    if (
      nextLines.length === current.length &&
      nextLines.every((line, index) => line.quantity === current[index]?.quantity)
    ) return
    setCartError(null)
    void commitLines(nextLines)
  }, [commitLines])

  const removeItem = useCallback((productId: string) => {
    const current = linesRef.current
    const nextLines = current.filter((line) => line.product.id !== productId)
    if (nextLines.length === current.length) return
    setCartError(null)
    void commitLines(nextLines)
  }, [commitLines])

  const clearCart = useCallback(() => {
    // Successful checkout clears the exact Redis cart revision in Order Service.
    void commitLines([], false)
  }, [commitLines])

  const retrySync = useCallback(() => {
    setCartError(null)
    if (!userId) return
    if (!isReady) {
      void hydrateAccountCart()
      return
    }
    writeStorageFlag(getPendingSyncKey(userId), true)
    void enqueueBackendSnapshot(linesRef.current)
  }, [enqueueBackendSnapshot, hydrateAccountCart, isReady, userId])

  const value = useMemo<CartContextValue>(() => {
    const lines = cartState.scope === scope ? cartState.lines : []
    return {
      lines,
      itemCount: lines.reduce((total, line) => total + line.quantity, 0),
      subtotal: lines.reduce((total, line) => total + line.product.price * line.quantity, 0),
      isReady,
      isSyncing,
      syncError,
      cartError,
      addItem,
      setQuantity,
      removeItem,
      clearCart,
      retrySync,
    }
  }, [cartState.lines, cartState.scope, scope, isReady, isSyncing, syncError, cartError, addItem, setQuantity, removeItem, clearCart, retrySync])

  return <CartContext.Provider value={value}>{children}</CartContext.Provider>
}

// eslint-disable-next-line react-refresh/only-export-components
export function useCart() {
  const context = useContext(CartContext)
  if (!context) throw new Error('useCart must be used inside CartProvider')
  return context
}
