import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import {
  AlertCircle, ArrowDownToLine, ArrowRight, CheckCircle2, ChevronLeft, ChevronRight,
  FileSpreadsheet, FileUp, History, Package, Pencil, Plus, Power, RefreshCw,
  Search, ShieldCheck, Trash2, UploadCloud, X,
} from 'lucide-react'
import axios from 'axios'
import {
  adminService,
  type AdminProduct,
  type AdminProductAuditPage,
  type AdminProductPage,
  type BulkImportResult,
} from '../../../services/api/adminService'
import AdminProductFormModal from './AdminProductFormModal'

const MAX_FILE_BYTES = 1_000_000

function isBulkImportResult(value: unknown): value is BulkImportResult {
  if (!value || typeof value !== 'object') return false
  const candidate = value as Record<string, unknown>
  return typeof candidate.successful === 'boolean'
    && typeof candidate.totalRows === 'number'
    && typeof candidate.importedCount === 'number'
    && Array.isArray(candidate.errors)
}

function getApiErrorMessage(value: unknown): string | null {
  if (!value || typeof value !== 'object') return null
  const candidate = value as Record<string, unknown>
  return typeof candidate.message === 'string' && candidate.message.trim()
    ? candidate.message
    : typeof candidate.error === 'string' && candidate.error.trim()
      ? candidate.error
      : null
}

function money(value: number) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency', currency: 'INR', maximumFractionDigits: 2,
  }).format(value)
}

export default function AdminProductsPage() {
  const inputRef = useRef<HTMLInputElement>(null)
  const [pageData, setPageData] = useState<AdminProductPage | null>(null)
  const [query, setQuery] = useState('')
  const [page, setPage] = useState(0)
  const [loading, setLoading] = useState(true)
  const [file, setFile] = useState<File | null>(null)
  const [csv, setCsv] = useState('')
  const [dragging, setDragging] = useState(false)
  const [importing, setImporting] = useState(false)
  const [result, setResult] = useState<BulkImportResult | null>(null)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [formProduct, setFormProduct] = useState<AdminProduct | null | undefined>(undefined)
  const [actionBusyId, setActionBusyId] = useState<string | null>(null)
  const [actionModal, setActionModal] = useState<
    | { type: 'status'; product: AdminProduct; nextActive: boolean }
    | { type: 'delete'; product: AdminProduct }
    | null
  >(null)
  const [deleteReason, setDeleteReason] = useState('')
  const [deleteReasonDetails, setDeleteReasonDetails] = useState('')
  const [deleteAcknowledged, setDeleteAcknowledged] = useState(false)
  const [statusReason, setStatusReason] = useState('Catalog maintenance')
  const [modalError, setModalError] = useState('')
  const [auditOpen, setAuditOpen] = useState(false)
  const [auditData, setAuditData] = useState<AdminProductAuditPage | null>(null)
  const [auditLoading, setAuditLoading] = useState(false)

  const loadProducts = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const data = await adminService.getProducts({
        q: query.trim() || undefined,
        page,
        size: 12,
      })

      setPageData(data)
      setError('')
    } catch {
      setError(
        'Could not load catalogue. Confirm your ADMIN session is still active and the product service is healthy.',
      )
    } finally {
      setLoading(false)
    }
  }, [query, page])

  useEffect(() => {
    // Defer the request so state updates happen outside the synchronous effect body.
    const timerId = window.setTimeout(() => {
      void loadProducts()
    }, 0)

    return () => window.clearTimeout(timerId)
  }, [loadProducts])

  const previewLines = useMemo(
    () => csv.split(/\r?\n/).filter((line) => line.trim()).slice(0, 5),
    [csv],
  )
  const previewCount = useMemo(
    () => Math.max(0, csv.split(/\r?\n/).filter((line) => line.trim()).length - 1),
    [csv],
  )

  async function selectFile(nextFile?: File) {
    if (!nextFile) return
    setFile(null)
    setCsv('')
    setResult(null)
    setError('')
    if (inputRef.current) inputRef.current.value = ''
    if (!nextFile.name.toLowerCase().endsWith('.csv')) {
      setError('Choose a .csv file. Download the ShopSphere template if you need the required column structure.')
      return
    }
    if (nextFile.size > MAX_FILE_BYTES) {
      setError('This file is larger than 1 MB. Split the catalogue into smaller batches of up to 1,000 rows.')
      return
    }
    try {
      const bytes = await nextFile.arrayBuffer()
      const text = new TextDecoder('utf-8', { fatal: true }).decode(bytes)
      if (!text.trim()) {
        setError('The selected CSV file is empty.')
        return
      }
      setFile(nextFile)
      setCsv(text)
    } catch {
      setError('The selected file is not valid UTF-8 or could not be read. Save it as UTF-8 CSV and try again.')
    }
  }

  async function downloadTemplate() {
    try {
      const blob = await adminService.downloadTemplate()
      const url = URL.createObjectURL(blob)
      const anchor = document.createElement('a')
      anchor.href = url
      anchor.download = 'shopsphere-products-template.csv'
      anchor.click()
      window.setTimeout(() => URL.revokeObjectURL(url), 1_000)
    } catch {
      setError('Could not download the CSV template. Please try again.')
    }
  }

  async function runImport() {
    if (!file || !csv) return
    setImporting(true)
    setError('')
    setResult(null)
    setNotice('')
    try {
      const response = await adminService.importCsv(csv)
      setResult(response)
      // A completed import consumes the file even when some rows were rejected.
      setFile(null)
      setCsv('')
      if (inputRef.current) inputRef.current.value = ''
      if (response.importedCount > 0) {
        setPage(0)
        // loadProducts uses the current page/query; the page reset triggers its own refresh.
        if (page === 0) await loadProducts()
      }
    } catch (caught) {
      if (axios.isAxiosError<unknown>(caught)) {
        const payload = caught.response?.data
        if (isBulkImportResult(payload)) {
          setResult(payload)
        } else {
          setError(getApiErrorMessage(payload)
            ?? 'Import could not be completed. Check the service connection and try again.')
        }
      } else {
        setError('Import could not be completed. Check the service connection and try again.')
      }
    } finally {
      setImporting(false)
    }
  }

  function clearFile() {
    setFile(null)
    setCsv('')
    setResult(null)
    if (inputRef.current) inputRef.current.value = ''
  }

  function openStatusModal(product: AdminProduct) {
    setModalError('')
    setStatusReason(product.active ? 'Catalog maintenance' : 'Product ready for sale')
    setActionModal({ type: 'status', product, nextActive: !product.active })
  }

  function openDeleteModal(product: AdminProduct) {
    setDeleteReason('')
    setDeleteReasonDetails('')
    setDeleteAcknowledged(false)
    setModalError('')
    setActionModal({ type: 'delete', product })
  }

  function closeActionModal() {
    if (actionBusyId) return
    setActionModal(null)
    setDeleteReason('')
    setDeleteReasonDetails('')
    setDeleteAcknowledged(false)
    setModalError('')
  }

  async function confirmStatusChange() {
    if (!actionModal || actionModal.type !== 'status') return
    const { product, nextActive } = actionModal
    const action = nextActive ? 'reactivate' : 'deactivate'

    if (!statusReason) {
      setModalError('Please select a reason before continuing.')
      return
    }

    setActionBusyId(product.id)
    setModalError('')
    setError('')
    setNotice('')
    try {
      await adminService.changeProductStatus(product.id, {
        active: nextActive,
        reason: `${action === 'deactivate' ? 'Deactivation' : 'Reactivation'}: ${statusReason}`,
      })
      setNotice(`${product.name} was ${nextActive ? 'reactivated' : 'deactivated'}.`)
      setActionModal(null)
      await loadProducts()
      if (auditOpen) await loadAudit()
    } catch (caught) {
      setModalError(getApiErrorMessage(axios.isAxiosError(caught) ? caught.response?.data : null)
        ?? `Could not ${action} this product. Please try again.`)
    } finally {
      setActionBusyId(null)
    }
  }

  async function confirmPermanentDelete() {
    if (!actionModal || actionModal.type !== 'delete') return
    const { product } = actionModal
    const reason = deleteReason === 'Other' && deleteReasonDetails.trim()
      ? `Other: ${deleteReasonDetails.trim()}`
      : deleteReason

    if (!deleteReason) {
      setModalError('Please select an audit reason.')
      return
    }
    if (reason.length > 500) {
      setModalError('The audit reason must be 500 characters or fewer.')
      return
    }
    if (!deleteAcknowledged) {
      setModalError('Please acknowledge that permanent deletion cannot be undone.')
      return
    }

    setActionBusyId(product.id)
    setModalError('')
    setError('')
    setNotice('')
    try {
      const response = await adminService.permanentlyDeleteProduct(product.id, reason)
      setNotice(response.message)
      setActionModal(null)
      setDeleteReason('')
      setDeleteReasonDetails('')
      setDeleteAcknowledged(false)
      if (page > 0 && pageData?.items.length === 1) setPage((current) => Math.max(0, current - 1))
      else await loadProducts()
      if (auditOpen) await loadAudit()
    } catch (caught) {
      setModalError(getApiErrorMessage(axios.isAxiosError(caught) ? caught.response?.data : null)
        ?? 'Permanent deletion was rejected. Check active order reservations and try again.')
    } finally {
      setActionBusyId(null)
    }
  }

  async function loadAudit() {
    setAuditLoading(true)
    try {
      setAuditData(await adminService.getDeletionAudit(0, 20))
    } catch (caught) {
      setError(getApiErrorMessage(axios.isAxiosError(caught) ? caught.response?.data : null)
        ?? 'Could not load the product deletion audit.')
    } finally {
      setAuditLoading(false)
    }
  }

  async function toggleAudit() {
    const nextOpen = !auditOpen
    setAuditOpen(nextOpen)
    if (nextOpen) await loadAudit()
  }

  async function handleProductSaved(product: AdminProduct) {
    setFormProduct(undefined)
    setNotice(`Product ${product.sku} was ${product.id ? 'saved' : 'created'} successfully.`)
    if (page !== 0) setPage(0)
    else await loadProducts()
  }

  return (
    <div>
      <div className="admin-page-head">
        <div>
          <div className="admin-kicker"><Package size={13} /> CATALOGUE OPERATIONS <span style={{ color: '#53627a' }}>/</span> 02</div>
          <h1 className="admin-page-title">Products, at scale.</h1>
          <p className="admin-page-subtitle">Manage product records, catalogue visibility and bulk imports.</p>
        </div>
        <div style={{ display: 'flex', gap: 9, flexWrap: 'wrap' }}>
          <button
            className="admin-secondary-btn"
            onClick={() => {
              setLoading(true)
              void loadProducts()
            }}
            disabled={loading}
          >
            <RefreshCw size={13} className={loading ? 'animate-spin' : ''} /> Refresh
          </button>
          <button className="admin-primary-btn" onClick={() => setFormProduct(null)}>
            <Plus size={14} /> Add product
          </button>
        </div>
      </div>

      {error && <div className="admin-result error" role="alert"><AlertCircle size={14} style={{ verticalAlign: 'middle', marginRight: 7 }} />{error}</div>}
      {notice && <div className="admin-result" role="status"><CheckCircle2 size={14} style={{ verticalAlign: 'middle', marginRight: 7 }} />{notice}</div>}

      <div className="admin-import-grid">
        <section className="admin-panel">
          <div className="admin-panel-head">
            <div><div className="admin-panel-title">Bulk product intake</div><div className="admin-panel-caption">CSV ingestion pipeline · row-level partial import</div></div>
            <span className="admin-stat-icon"><FileSpreadsheet size={16} /></span>
          </div>
          <div className="admin-panel-body">
            <div
              className={`admin-dropzone${dragging ? ' dragging' : ''}`}
              onDragOver={(event) => { event.preventDefault(); setDragging(true) }}
              onDragLeave={() => setDragging(false)}
              onDrop={(event) => { event.preventDefault(); setDragging(false); void selectFile(event.dataTransfer.files[0]) }}
            >
              <div>
                <div className="admin-drop-icon" style={{ margin: '0 auto' }}><UploadCloud size={22} /></div>
                <h3>Drop your catalogue file here</h3>
                <p>or browse your device. UTF-8 CSV · maximum 1 MB · up to 1,000 product rows per batch.</p>
                <label className="admin-primary-btn">
                  <FileUp size={14} /> Choose CSV file
                  <input ref={inputRef} type="file" accept=".csv,text/csv" hidden onChange={(event) => void selectFile(event.target.files?.[0])} />
                </label>
              </div>
            </div>

            {file && <div className="admin-file-meta">
              <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <FileSpreadsheet size={15} style={{ color: '#6ee7d2' }} />
                <strong style={{ color: '#dce8f5' }}>{file.name}</strong>
                <span>{(file.size / 1024).toFixed(1)} KB · about {previewCount.toLocaleString('en-IN')} rows</span>
              </span>
              <button aria-label="Remove file" onClick={clearFile} style={{ color: '#8fa0b6' }}><X size={15} /></button>
            </div>}

            {file && <div className="admin-preview">
              <div className="admin-preview-head"><span>FILE PREVIEW</span><span>First {Math.min(4, previewLines.length - 1)} visible lines</span></div>
              <div className="admin-table-wrap"><table className="admin-table"><tbody>
                {previewLines.map((line, index) => <tr key={`${index}-${line}`}><td style={{ color: index === 0 ? '#8fe5d6' : '#a9b9cb', fontFamily: 'ui-monospace,monospace', fontSize: 9 }}>{line.length > 130 ? `${line.slice(0, 130)}…` : line}</td></tr>)}
              </tbody></table></div>
            </div>}

            {result && <div className={`admin-result${result.errors.length > 0 ? ' error' : ''}`} role="status">
              {result.importedCount > 0
                ? <><CheckCircle2 size={15} style={{ verticalAlign: 'middle', marginRight: 7 }} />Imported {result.importedCount.toLocaleString('en-IN')} of {result.totalRows.toLocaleString('en-IN')} products. {result.errors.length > 0 ? `${result.errors.length} defective row(s) were skipped.` : 'All rows were imported.'} The catalogue has been refreshed.</>
                : <><AlertCircle size={15} style={{ verticalAlign: 'middle', marginRight: 7 }} />No products passed validation, so nothing was imported.</>}
              {result.errors.length > 0 && <ul className="admin-error-list">{result.errors.slice(0, 12).map((item, index) => <li key={`${item.row}-${item.sku}-${index}`}>{item.row > 0 ? `Row ${item.row}` : 'Catalogue'}{item.sku ? ` · ${item.sku}` : ''}: {item.message}</li>)}</ul>}
              {result.errors.length > 12 && <div style={{ marginTop: 6 }}>And {result.errors.length - 12} more rejected row(s).</div>}
            </div>}

            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 12, marginTop: 16, flexWrap: 'wrap' }}>
              <button className="admin-secondary-btn" onClick={() => void downloadTemplate()}><ArrowDownToLine size={14} /> Download CSV template</button>
              <button className="admin-primary-btn" onClick={() => void runImport()} disabled={!file || importing}>
                {importing ? <><RefreshCw size={14} className="animate-spin" /> Validating & importing…</> : <>Validate & import batch <ArrowRight size={14} /></>}
              </button>
            </div>
          </div>
        </section>

        <aside className="admin-panel">
          <div className="admin-panel-head"><div><div className="admin-panel-title">Import protocol</div><div className="admin-panel-caption">Designed for safe, repeatable catalogue intake</div></div><ShieldCheck size={17} style={{ color: '#6ee7d2' }} /></div>
          <div className="admin-panel-body">
            <div className="admin-helper-list">
              <div className="admin-helper-item"><CheckCircle2 size={15} /><span><strong style={{ color: '#dce8f5' }}>Partial row import</strong><br />Each row is validated independently. Valid products are saved while defective rows are reported and skipped.</span></div>
              <div className="admin-helper-item"><CheckCircle2 size={15} /><span><strong style={{ color: '#dce8f5' }}>Duplicate protection</strong><br />Existing SKUs and duplicates inside the same file are rejected before import.</span></div>
              <div className="admin-helper-item"><CheckCircle2 size={15} /><span><strong style={{ color: '#dce8f5' }}>Verified product images</strong><br />Every imported image is fetched from an allowlisted HTTPS host, decoded, checked and stored in ShopSphere media. A failed image rejects only its product row.</span></div>
              <div className="admin-helper-item"><CheckCircle2 size={15} /><span><strong style={{ color: '#dce8f5' }}>Cache consistency</strong><br />Catalogue cache version changes only after a successful database commit.</span></div>
            </div>
            <div style={{ marginTop: 19, paddingTop: 15, borderTop: '1px solid var(--admin-line)' }}>
              <div className="admin-panel-title" style={{ marginBottom: 9 }}>Required columns</div>
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>{['sku', 'name', 'category', 'price', 'stock', 'imageUrl'].map((key) => <code className="admin-code-chip" key={key}>{key}</code>)}</div>
              <p style={{ color: '#74849a', fontSize: 9, lineHeight: 1.7, marginTop: 10 }}>Optional columns: <code className="admin-code-chip">description</code> and <code className="admin-code-chip">currency</code>. Currency accepts <code className="admin-code-chip">INR</code> or <code className="admin-code-chip">USD</code>; if the column is omitted, prices are treated as INR. Every product row must include an imageUrl from an allowlisted host. USD rows use one fresh exchange-rate snapshot for the batch. Use standard CSV quoting for fields containing commas or line breaks.</p>
            </div>
          </div>
        </aside>
      </div>

      <section className="admin-panel" style={{ marginTop: 16 }}>
        <div className="admin-panel-head" style={{ flexWrap: 'wrap' }}>
          <div>
            <div className="admin-panel-title">Live product catalogue</div>
            <div className="admin-panel-caption">{pageData ? `${pageData.totalElements.toLocaleString('en-IN')} records · newest first` : 'Live records from product-service'}</div>
          </div>
          <div style={{ display: 'flex', alignItems: 'center', gap: 9, flexWrap: 'wrap' }}>
            <div className="admin-search-wrap"><Search size={14} /><input className="admin-search-input" value={query} onChange={(event) => { setQuery(event.target.value); setPage(0) }} placeholder="Search name, SKU or category…" /></div>
            <button className="admin-secondary-btn" onClick={() => void toggleAudit()}><History size={14} /> {auditOpen ? 'Hide audit' : 'Deletion audit'}</button>
          </div>
        </div>

        {loading ? <div className="admin-loading">Loading catalogue records…</div>
          : !pageData?.items.length ? <div className="admin-empty">No products found. Use Add product or the bulk importer to populate your catalogue.</div>
            : <div className="admin-table-wrap"><table className="admin-table">
              <thead><tr><th>PRODUCT</th><th>SKU</th><th>CATEGORY</th><th>PRICE</th><th>AVAILABLE</th><th>STATUS</th><th>ACTIONS</th></tr></thead>
              <tbody>{pageData.items.map((product: AdminProduct) => <tr key={product.id}>
                <td><div className="admin-product-cell"><div className="admin-product-thumb">{product.imageUrl ? <img src={product.imageUrl} alt="" /> : <Package size={15} />}</div><div><strong>{product.name}</strong><small>{product.id.slice(0, 8)}</small></div></div></td>
                <td>{product.sku}</td>
                <td>{product.category}</td>
                <td>{money(product.price)}</td>
                <td><span className={`admin-stock-pill${product.availableStock <= 5 ? ' low' : ' ok'}`}>{product.availableStock}</span></td>
                <td><span className={`admin-stock-pill${product.active ? ' ok' : ' low'}`}>{product.active ? 'ACTIVE' : 'INACTIVE'}</span></td>
                <td><div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                  <button className="admin-secondary-btn" title="Edit product" aria-label={`Edit ${product.name}`} disabled={actionBusyId === product.id} onClick={() => setFormProduct(product)} style={{ padding: '6px 8px' }}><Pencil size={13} /></button>
                  <button className="admin-secondary-btn" title={product.active ? 'Deactivate product' : 'Reactivate product'} aria-label={product.active ? `Deactivate ${product.name}` : `Reactivate ${product.name}`} disabled={actionBusyId === product.id} onClick={() => openStatusModal(product)} style={{ padding: '6px 8px' }}><Power size={13} /></button>
                  <button className="admin-secondary-btn" title="Permanently delete product" aria-label={`Permanently delete ${product.name}`} disabled={actionBusyId === product.id} onClick={() => openDeleteModal(product)} style={{ padding: '6px 8px', color: '#ff9ca5', borderColor: 'rgba(255,143,154,.2)' }}><Trash2 size={13} /></button>
                </div></td>
              </tr>)}</tbody>
            </table></div>}

        {pageData && <div className="admin-pagination">
          <span>Showing {pageData.items.length} of {pageData.totalElements.toLocaleString('en-IN')} products</span>
          <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <span>Page {pageData.totalPages === 0 ? 0 : pageData.page + 1} / {pageData.totalPages}</span>
            <button disabled={page <= 0} onClick={() => setPage((value) => Math.max(0, value - 1))}><ChevronLeft size={13} /></button>
            <button disabled={pageData.page + 1 >= pageData.totalPages} onClick={() => setPage((value) => value + 1)}><ChevronRight size={13} /></button>
          </div>
        </div>}
      </section>

      {auditOpen && <section className="admin-panel" style={{ marginTop: 15 }}>
        <div className="admin-panel-head"><div><div className="admin-panel-title">Product lifecycle audit</div><div className="admin-panel-caption">Deactivation, reactivation and permanent deletion events</div></div><button className="admin-secondary-btn" onClick={() => void loadAudit()} disabled={auditLoading}><RefreshCw size={13} className={auditLoading ? 'animate-spin' : ''} /> Refresh</button></div>
        {auditLoading ? <div className="admin-loading">Loading audit history…</div>
          : !auditData?.items.length ? <div className="admin-empty">No product lifecycle events have been recorded yet.</div>
            : <div className="admin-table-wrap"><table className="admin-table">
              <thead><tr><th>WHEN</th><th>ACTION</th><th>PRODUCT</th><th>SKU</th><th>ADMIN</th><th>REASON</th></tr></thead>
              <tbody>{auditData.items.map((item) => <tr key={item.id}>
                <td>{new Date(item.createdAt).toLocaleString('en-IN')}</td>
                <td><span className={`admin-stock-pill${item.action === 'PERMANENTLY_DELETED' ? ' low' : ' ok'}`}>{item.action.replaceAll('_', ' ')}</span></td>
                <td>{item.productName}</td><td>{item.sku}</td><td>{item.actorEmail}</td><td style={{ whiteSpace: 'normal', minWidth: 180 }}>{item.reason}</td>
              </tr>)}</tbody>
            </table></div>}
        {auditData && <div className="admin-pagination"><span>{auditData.totalElements.toLocaleString('en-IN')} audit events</span><span>Latest 20 shown</span></div>}
      </section>}

      {actionModal && (
        <div
          onMouseDown={(event) => { if (event.target === event.currentTarget) closeActionModal() }}
          style={{
            position: 'fixed', inset: 0, zIndex: 1000, display: 'grid', placeItems: 'center',
            padding: 20, background: 'rgba(3, 8, 18, .76)', backdropFilter: 'blur(5px)',
          }}
        >
          <section
            role="dialog"
            aria-modal="true"
            aria-labelledby="product-action-title"
            aria-describedby="product-action-description"
            style={{
              width: 'min(100%, 520px)', maxHeight: 'min(90vh, 760px)', overflowY: 'auto',
              background: '#101b2b', color: '#e5edf7', border: '1px solid #2a3b52',
              borderRadius: 16, padding: 24, boxShadow: '0 24px 80px rgba(0,0,0,.5)',
            }}
          >
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 12 }}>
              <div>
                <div style={{ color: actionModal.type === 'delete' ? '#ff9ca5' : '#6ee7d2', fontSize: 10, letterSpacing: 1.5, fontWeight: 800 }}>
                  {actionModal.type === 'delete' ? 'IRREVERSIBLE ACTION' : 'PRODUCT LIFECYCLE'}
                </div>
                <h2 id="product-action-title" style={{ margin: '7px 0 0', fontSize: 21 }}>
                  {actionModal.type === 'delete'
                    ? 'Permanently delete product'
                    : actionModal.nextActive ? 'Reactivate product' : 'Deactivate product'}
                </h2>
              </div>
              <button type="button" aria-label="Close confirmation" onClick={closeActionModal} disabled={!!actionBusyId}
                className="admin-secondary-btn" style={{ padding: 7 }}>
                <X size={17} />
              </button>
            </div>

            <p id="product-action-description" style={{ color: '#a9b9cb', lineHeight: 1.7, margin: '18px 0' }}>
              {actionModal.type === 'delete'
                ? <>You are about to permanently remove <strong style={{ color: '#fff' }}>{actionModal.product.name}</strong> ({actionModal.product.sku}) from the product catalogue. This cannot be undone. Historical order and audit records are retained. The server may reject deletion when active order reservations or other integrity constraints prevent it.</>
                : actionModal.nextActive
                  ? <>Reactivate <strong style={{ color: '#fff' }}>{actionModal.product.name}</strong>? It will become visible in the customer catalogue again.</>
                  : <>Deactivate <strong style={{ color: '#fff' }}>{actionModal.product.name}</strong>? It will disappear from the customer catalogue, but its product record and order history will remain.</>}
            </p>

            {actionModal.type === 'status' && (
              <label style={{ display: 'grid', gap: 7, marginBottom: 18, color: '#c8d5e5', fontSize: 12, fontWeight: 700 }}>
                {actionModal.nextActive ? 'Reactivation reason' : 'Deactivation reason'}
                <select
                  value={statusReason}
                  onChange={(event) => setStatusReason(event.target.value)}
                  disabled={!!actionBusyId}
                  style={{ width: '100%', boxSizing: 'border-box', padding: 11, borderRadius: 9, border: '1px solid #34465e', background: '#0b1421', color: '#e5edf7', font: 'inherit' }}
                >
                  {(actionModal.nextActive
                    ? ['Product ready for sale', 'Stock replenished', 'Issue resolved', 'Other']
                    : ['Catalog maintenance', 'Temporarily out of stock', 'Product discontinued', 'Compliance or quality review', 'Pricing or listing issue', 'Other']
                  ).map((reason) => <option key={reason} value={reason}>{reason}</option>)}
                </select>
              </label>
            )}

            {actionModal.type === 'delete' && (
              <div style={{ display: 'grid', gap: 14, marginBottom: 18 }}>
                <label style={{ display: 'grid', gap: 7, color: '#c8d5e5', fontSize: 12, fontWeight: 700 }}>
                  Audit reason <span style={{ color: '#ff9ca5' }}>Required</span>
                  <select
                    value={deleteReason}
                    onChange={(event) => setDeleteReason(event.target.value)}
                    disabled={!!actionBusyId}
                    style={{ width: '100%', boxSizing: 'border-box', padding: 11, borderRadius: 9, border: '1px solid #34465e', background: '#0b1421', color: '#e5edf7', font: 'inherit' }}
                  >
                    <option value="">Select a reason</option>
                    <option value="Duplicate product listing">Duplicate product listing</option>
                    <option value="Product was created by mistake">Product was created by mistake</option>
                    <option value="Product is permanently discontinued">Product is permanently discontinued</option>
                    <option value="Product is invalid or inaccurate">Product is invalid or inaccurate</option>
                    <option value="Compliance or legal requirement">Compliance or legal requirement</option>
                    <option value="Other">Other</option>
                  </select>
                </label>
                {deleteReason === 'Other' && (
                  <label style={{ display: 'grid', gap: 7, color: '#c8d5e5', fontSize: 12, fontWeight: 700 }}>
                    Additional details <span style={{ color: '#8293a9', fontWeight: 400 }}>Optional</span>
                    <textarea
                      value={deleteReasonDetails}
                      onChange={(event) => setDeleteReasonDetails(event.target.value)}
                      maxLength={480}
                      rows={2}
                      placeholder="Briefly explain the reason…"
                      disabled={!!actionBusyId}
                      style={{ width: '100%', boxSizing: 'border-box', resize: 'vertical', padding: 11, borderRadius: 9, border: '1px solid #34465e', background: '#0b1421', color: '#e5edf7', font: 'inherit' }}
                    />
                    <span style={{ color: '#8293a9', fontSize: 10, fontWeight: 400 }}>{deleteReasonDetails.length}/480 characters</span>
                  </label>
                )}
                <label style={{ display: 'flex', alignItems: 'flex-start', gap: 10, color: '#c8d5e5', fontSize: 12, lineHeight: 1.5, cursor: 'pointer' }}>
                  <input
                    type="checkbox"
                    checked={deleteAcknowledged}
                    onChange={(event) => setDeleteAcknowledged(event.target.checked)}
                    disabled={!!actionBusyId}
                    style={{ marginTop: 2, accentColor: '#f87180' }}
                  />
                  <span>I understand this product will be permanently deleted and this action cannot be undone.</span>
                </label>
              </div>
            )}

            {modalError && <div role="alert" style={{ marginBottom: 16, padding: 11, borderRadius: 8, color: '#ffb7bd', background: 'rgba(190,55,70,.14)', border: '1px solid rgba(255,143,154,.3)', fontSize: 12 }}>{modalError}</div>}

            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 9, flexWrap: 'wrap' }}>
              <button type="button" className="admin-secondary-btn" onClick={closeActionModal} disabled={!!actionBusyId}>
                Cancel
              </button>
              <button
                type="button"
                className={actionModal.type === 'delete' ? 'admin-secondary-btn' : 'admin-primary-btn'}
                onClick={() => void (actionModal.type === 'delete' ? confirmPermanentDelete() : confirmStatusChange())}
                disabled={!!actionBusyId || (actionModal.type === 'delete' && (!deleteReason || !deleteAcknowledged))}
                style={actionModal.type === 'delete'
                  ? { color: '#ffb0b7', borderColor: 'rgba(255,143,154,.45)', background: 'rgba(190,55,70,.16)' }
                  : undefined}
              >
                {actionBusyId
                  ? 'Processing…'
                  : actionModal.type === 'delete'
                    ? 'Permanently delete'
                    : actionModal.nextActive ? 'Reactivate product' : 'Deactivate product'}
              </button>
            </div>
          </section>
        </div>
      )}

      {formProduct !== undefined && <AdminProductFormModal
        key={formProduct?.id ?? 'new-product'}
        product={formProduct}
        onClose={() => setFormProduct(undefined)}
        onSaved={(saved) => void handleProductSaved(saved)}
      />}
    </div>
  )
}
