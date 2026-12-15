import { useState } from 'react'
import {
  Apple,
  BookOpen,
  Camera,
  Cpu,
  Dumbbell,
  Headphones,
  House,
  Package,
  Shirt,
  Sparkles,
} from 'lucide-react'
import type { Product } from '../../../types/product'

interface ProductArtworkProps {
  product: Product
  className?: string
}

const categoryVisuals: Record<string, { icon: typeof Package; tone: string }> = {
  electronics: { icon: Cpu, tone: 'from-sky-100 to-blue-200 text-blue-900' },
  audio: { icon: Headphones, tone: 'from-violet-100 to-purple-200 text-purple-900' },
  accessories: { icon: Camera, tone: 'from-slate-100 to-slate-300 text-slate-800' },
  books: { icon: BookOpen, tone: 'from-amber-100 to-orange-200 text-orange-900' },
  groceries: { icon: Apple, tone: 'from-lime-100 to-green-200 text-green-900' },
  fashion: { icon: Shirt, tone: 'from-rose-100 to-pink-200 text-rose-900' },
  'home & kitchen': { icon: House, tone: 'from-orange-100 to-amber-200 text-amber-900' },
  'personal care': { icon: Sparkles, tone: 'from-pink-100 to-fuchsia-200 text-fuchsia-900' },
  'sports & fitness': { icon: Dumbbell, tone: 'from-teal-100 to-cyan-200 text-teal-900' },
}

function ProductArtwork({ product, className = '' }: ProductArtworkProps) {
  const [imageFailed, setImageFailed] = useState(false)
  const visual = categoryVisuals[product.category.toLowerCase()] ?? {
    icon: Package,
    tone: 'from-stone-100 to-stone-300 text-stone-800',
  }
  const Icon = visual.icon

  return (
    <div className={`relative overflow-hidden bg-gradient-to-br ${visual.tone} ${className}`}>
      {product.imageUrl && !imageFailed ? (
        <img
          src={product.imageUrl}
          alt={product.name}
          loading="lazy"
          decoding="async"
          onError={() => setImageFailed(true)}
          className="h-full w-full bg-white/45 object-contain p-3 transition duration-500 group-hover:scale-[1.03]"
        />
      ) : (
        <div className="flex h-full w-full items-center justify-center">
          <Icon aria-hidden="true" size={64} strokeWidth={1.15} />
        </div>
      )}
      <span className="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/5 to-transparent" />
    </div>
  )
}

export default ProductArtwork
