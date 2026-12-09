import { api } from './axios'

export interface AdminProduct {
  id: string
  sku: string
  name: string
  description: string | null
  category: string
  price: number
  availableStock: number
  imageUrl: string | null
  active: boolean
}

export interface AdminProductPage {
  items: AdminProduct[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface AdminProductSummary {
  totalProducts: number
  activeProducts: number
  activeCategories: number
  inactiveProducts: number
  totalUnits: number
  lowStockProducts: number
}

export interface CreateAdminProductRequest {
  sku: string
  name: string
  description: string | null
  category: string
  price: number
  stock: number
  imageUrl: string | null
}

export interface UpdateAdminProductRequest {
  sku: string
  name: string
  description: string | null
  category: string
  price: number
  imageUrl: string | null
}

export interface ProductStatusRequest {
  active: boolean
  reason?: string
}

export interface ProductDeleteResult {
  productId: string
  sku: string
  auditId: string
  message: string
}

export interface AdminProductAudit {
  id: string
  productId: string
  sku: string
  productName: string
  productCategory: string
  productPrice: number
  availableStock: number
  action: string
  reason: string
  actorEmail: string
  createdAt: string
}

export interface AdminProductAuditPage {
  items: AdminProductAudit[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface ImportRowError {
  row: number
  sku: string
  message: string
}

export interface BulkImportResult {
  successful: boolean
  totalRows: number
  importedCount: number
  errors: ImportRowError[]
}

export interface AdminProductQuery {
  q?: string
  page?: number
  size?: number
}

export interface AdminOrderItem {
  productId: string
  productName: string
  quantity: number
  unitPrice: number
}

export interface AdminOrder {
  id: string
  status: string
  paymentMethod: string
  totalAmount: number
  currency: string
  providerOrderId?: string | null
  failureReason?: string | null
  cancellationReason?: string | null
  cancelledAt?: string | null
  createdAt: string
  items: AdminOrderItem[]
  userId?: string
  userEmail?: string
  deliveryAddress?: {
    recipientName: string
    phone: string
    addressLine1: string
    addressLine2?: string | null
    city: string
    state: string
    postalCode: string
    country: string
    landmark?: string | null
  } | null
}

export interface AdminOrderFilters {
  status?: string
  paymentMethod?: string
}

export interface AdminOrderPage {
  content: AdminOrder[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  last: boolean
}

export const adminService = {
  async getOrders(page = 0, size = 20, filters: AdminOrderFilters = {}): Promise<AdminOrderPage> {
    const response = await api.get<AdminOrderPage>('/api/orders/admin', {
      params: { page, size, ...filters },
    })
    return response.data
  },
  async getProducts(params: AdminProductQuery = {}): Promise<AdminProductPage> {
    const response = await api.get<AdminProductPage>('/api/products/admin', { params })
    return response.data
  },

  async createProduct(payload: CreateAdminProductRequest): Promise<AdminProduct> {
    const response = await api.post<AdminProduct>('/api/products/admin', payload)
    return response.data
  },

  async updateProduct(id: string, payload: UpdateAdminProductRequest): Promise<AdminProduct> {
    const response = await api.put<AdminProduct>(`/api/products/admin/${encodeURIComponent(id)}`, payload)
    return response.data
  },

  async changeProductStatus(id: string, payload: ProductStatusRequest): Promise<AdminProduct> {
    const response = await api.patch<AdminProduct>(
      `/api/products/admin/${encodeURIComponent(id)}/status`, payload,
    )
    return response.data
  },

  async permanentlyDeleteProduct(id: string, reason: string): Promise<ProductDeleteResult> {
    const response = await api.delete<ProductDeleteResult>(
      `/api/products/admin/${encodeURIComponent(id)}/permanent`, { data: { reason } },
    )
    return response.data
  },

  async getDeletionAudit(page = 0, size = 20): Promise<AdminProductAuditPage> {
    const response = await api.get<AdminProductAuditPage>('/api/products/admin/deletion-audit', {
      params: { page, size },
    })
    return response.data
  },

  async getSummary(): Promise<AdminProductSummary> {
    const response = await api.get<AdminProductSummary>('/api/products/admin/summary')
    return response.data
  },

  async getLowStock(): Promise<AdminProduct[]> {
    const response = await api.get<AdminProduct[]>('/api/products/admin/low-stock')
    return response.data
  },

  async downloadTemplate(): Promise<Blob> {
    const response = await api.get<Blob>('/api/products/admin/import-template', { responseType: 'blob' })
    return response.data
  },

  async importCsv(csv: string): Promise<BulkImportResult> {
    const response = await api.post<BulkImportResult>('/api/products/admin/bulk-import', csv, {
      headers: { 'Content-Type': 'text/csv', Accept: 'application/json' },
      // The Product Service validates and stores remote product images before committing the batch.
      timeout: 180_000,
    })
    return response.data
  },
}
