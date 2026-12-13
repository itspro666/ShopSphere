import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { Bot, MessageCircle, Send, Sparkles, X } from 'lucide-react'
import { api } from '../../../services/api/axios'

type Product = {
  id: string
  name: string
  category: string
  price: number
  availableStock: number
  imageUrl?: string
}

type ChatMessage = {
  role: 'user' | 'assistant'
  content: string
  products?: Product[]
}

export default function ShoppingAssistant() {
  const [open, setOpen] = useState(false)
  const [input, setInput] = useState('')
  const [busy, setBusy] = useState(false)
  const [messages, setMessages] = useState<ChatMessage[]>([
    { role: 'assistant', content: 'Hi! I’m your ShopSphere shopping assistant. Tell me what you’re looking for, your preferred category, or your budget.' },
  ])

  async function sendMessage(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const message = input.trim()
    if (!message || busy) return

    const previous = messages
    setMessages((current) => [...current, { role: 'user', content: message }])
    setInput('')
    setBusy(true)

    try {
      const history = previous.slice(-10).map(({ role, content }) => ({ role, content }))
      const response = await api.post('/api/ai/chat', { message, history }, { timeout: 100000 })
      const reply = typeof response.data?.reply === 'string'
        ? response.data.reply
        : 'I could not prepare a response. Please try again.'
      setMessages((current) => [
        ...current,
        { role: 'assistant', content: reply, products: Array.isArray(response.data?.products) ? response.data.products : [] },
      ])
    } catch {
      setMessages((current) => [
        ...current,
        { role: 'assistant', content: 'The shopping assistant is temporarily unavailable. Please try again in a moment.' },
      ])
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="fixed bottom-5 right-5 z-[60]">
      {open && (
        <section
          aria-label="ShopSphere AI shopping assistant"
          className="mb-3 flex h-[min(680px,calc(100vh-110px))] w-[min(390px,calc(100vw-32px))] flex-col overflow-hidden rounded-3xl border border-violet-100 bg-white shadow-[0_24px_80px_rgba(35,20,65,0.24)]"
        >
          <header className="flex items-center justify-between bg-[#211735] px-5 py-4 text-white">
            <div className="flex items-center gap-3">
              <span className="grid h-10 w-10 place-items-center rounded-2xl bg-violet-400/20"><Sparkles size={20} /></span>
              <div>
                <h2 className="text-sm font-extrabold">ShopSphere AI</h2>
                <p className="mt-0.5 text-[11px] text-violet-200">Local AI shopping assistant</p>
              </div>
            </div>
            <button type="button" onClick={() => setOpen(false)} aria-label="Close assistant" className="grid h-9 w-9 place-items-center rounded-full text-white/75 hover:bg-white/10 hover:text-white"><X size={18} /></button>
          </header>

          <div className="flex-1 space-y-4 overflow-y-auto bg-[#faf9fc] px-4 py-4" aria-live="polite">
            {messages.map((message, index) => (
              <div key={index} className={message.role === 'user' ? 'ml-auto max-w-[88%]' : 'mr-auto max-w-[94%]'}>
                <div className={message.role === 'user'
                  ? 'rounded-2xl rounded-br-md bg-violet-600 px-4 py-3 text-sm leading-6 text-white'
                  : 'rounded-2xl rounded-bl-md border border-stone-100 bg-white px-4 py-3 text-sm leading-6 text-stone-700 shadow-sm'}>
                  {message.content}
                </div>
                {message.products && message.products.length > 0 && (
                  <div className="mt-2 space-y-2">
                    {message.products.slice(0, 4).map((product) => (
                      <Link key={product.id} to={`/products/${product.id}`} onClick={() => setOpen(false)} className="flex items-center gap-3 rounded-2xl border border-stone-100 bg-white p-2.5 shadow-sm transition hover:border-violet-200">
                        {product.imageUrl ? (
                          <img src={product.imageUrl} alt="" className="h-14 w-14 rounded-xl bg-stone-50 object-contain" loading="lazy" />
                        ) : (
                          <span className="grid h-14 w-14 place-items-center rounded-xl bg-violet-50 text-violet-500"><Bot size={20} /></span>
                        )}
                        <span className="min-w-0 flex-1">
                          <span className="block truncate text-xs font-bold text-stone-800">{product.name}</span>
                          <span className="mt-1 block text-[11px] text-stone-500">{product.category}</span>
                          <span className="mt-1 block text-xs font-extrabold text-violet-700">₹{Number(product.price).toLocaleString('en-IN')}</span>
                        </span>
                      </Link>
                    ))}
                  </div>
                )}
              </div>
            ))}
            {busy && <div className="mr-auto rounded-2xl bg-white px-4 py-3 text-xs text-stone-500 shadow-sm">Checking the ShopSphere catalogue…</div>}
          </div>

          <form onSubmit={sendMessage} className="flex items-center gap-2 border-t border-stone-100 bg-white p-3">
            <input
              value={input}
              onChange={(event) => setInput(event.target.value)}
              maxLength={4000}
              placeholder="Ask about products or budget…"
              aria-label="Message ShopSphere AI"
              className="h-11 min-w-0 flex-1 rounded-full border border-stone-200 bg-stone-50 px-4 text-sm outline-none transition focus:border-violet-400 focus:bg-white focus:ring-2 focus:ring-violet-100"
            />
            <button type="submit" disabled={!input.trim() || busy} aria-label="Send message" className="grid h-11 w-11 shrink-0 place-items-center rounded-full bg-violet-600 text-white transition hover:bg-violet-700 disabled:cursor-not-allowed disabled:opacity-40"><Send size={17} /></button>
          </form>
          <p className="bg-white px-4 pb-3 text-center text-[10px] text-stone-400">Product facts come from the live catalogue. Orders and payments stay in ShopSphere checkout.</p>
        </section>
      )}

      <button
        type="button"
        onClick={() => setOpen((current) => !current)}
        aria-label={open ? 'Close AI shopping assistant' : 'Open AI shopping assistant'}
        aria-expanded={open}
        className="ml-auto flex h-14 items-center gap-2 rounded-full bg-[#211735] px-5 text-sm font-bold text-white shadow-[0_12px_35px_rgba(33,23,53,0.32)] transition hover:-translate-y-0.5 hover:bg-violet-800 focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-violet-200"
      >
        {open ? <X size={19} /> : <MessageCircle size={19} />}
        <span>{open ? 'Close' : 'Ask AI'}</span>
      </button>
    </div>
  )
}
