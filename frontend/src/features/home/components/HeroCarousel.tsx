import { useEffect, useRef, useState } from 'react'
import type { TouchEvent } from 'react'
import { ArrowRight, CheckCircle2, PackageCheck, ShieldCheck } from 'lucide-react'
import { Link } from 'react-router-dom'

import electronicsImage from '../../../assets/collection-electronics.jpg'
import fashionImage from '../../../assets/collection-fashion.jpg'
import groceriesImage from '../../../assets/collection-groceries.jpg'
import homeKitchenImage from '../../../assets/collection-home-kitchen.jpg'
import './HeroCarousel.css'

type HeroSlide = {
  category: string
  eyebrow: string
  headline: string
  accent: string
  description: string
  image: string
  imageAlt: string
  caption: string
  background: string
}

const slides: HeroSlide[] = [
  {
    category: 'Electronics',
    eyebrow: 'Technology for every day',
    headline: 'Find your next',
    accent: 'good thing.',
    description: 'Discover smarter tech, everyday gadgets and accessories that make life a little easier.',
    image: electronicsImage,
    imageAlt: 'Laptops, headphones and everyday electronics',
    caption: 'Big ideas. Brilliant everyday tech.',
    background: 'bg-[radial-gradient(ellipse_at_65%_42%,rgba(205,177,245,0.42),transparent_38%),radial-gradient(ellipse_at_18%_90%,rgba(255,218,226,0.48),transparent_34%),linear-gradient(112deg,#fbf9fd_0%,#f1eafa_53%,#fff5f2_100%)]',
  },
  {
    category: 'Fashion',
    eyebrow: 'Trendy styles for everyone',
    headline: 'Style that speaks,',
    accent: 'your way.',
    description: 'Explore the latest fashion – clothing, footwear, accessories and more for every occasion.',
    image: fashionImage,
    imageAlt: 'Fashion collection featuring clothing and accessories',
    caption: 'New styles for every season.',
    background: 'bg-[radial-gradient(ellipse_at_68%_38%,rgba(255,190,202,0.5),transparent_40%),radial-gradient(ellipse_at_15%_88%,rgba(244,214,225,0.6),transparent_36%),linear-gradient(112deg,#fff8f7_0%,#f8e9ee_54%,#fff4ed_100%)]',
  },
  {
    category: 'Groceries',
    eyebrow: 'Fresh from the farm',
    headline: 'Daily groceries,',
    accent: 'always fresh.',
    description: 'From fresh fruits & vegetables to pantry staples and household essentials – all in one place.',
    image: groceriesImage,
    imageAlt: 'Fresh grocery essentials and produce',
    caption: 'Farm-fresh picks, delivered to you.',
    background: 'bg-[radial-gradient(ellipse_at_68%_38%,rgba(181,220,178,0.5),transparent_40%),radial-gradient(ellipse_at_15%_88%,rgba(230,239,210,0.65),transparent_36%),linear-gradient(112deg,#f8fbf4_0%,#eaf3e7_54%,#fff8ed_100%)]',
  },
  {
    category: 'Home & Kitchen',
    eyebrow: 'Make your house a home',
    headline: 'Make room for',
    accent: 'better living.',
    description: 'Find thoughtful home comforts, kitchen favourites and little upgrades for every space.',
    image: homeKitchenImage,
    imageAlt: 'Home and kitchen collection with decor and essentials',
    caption: 'Comfort, function & style – for every room.',
    background: 'bg-[radial-gradient(ellipse_at_68%_38%,rgba(226,197,165,0.52),transparent_40%),radial-gradient(ellipse_at_15%_88%,rgba(242,225,207,0.65),transparent_36%),linear-gradient(112deg,#fcf8f2_0%,#f3e8dc_54%,#fff8f1_100%)]',
  },
]

type HeroCarouselProps = {
  categoryFor: (category: string) => string
  onActiveCategoryChange?: (category: string) => void
}

function HeroCarousel({ categoryFor, onActiveCategoryChange }: HeroCarouselProps) {
  const [activeIndex, setActiveIndex] = useState(0)
  const touchStartX = useRef<number | null>(null)
  const activeSlide = slides[activeIndex]

  useEffect(() => {
    onActiveCategoryChange?.(activeSlide.category)
  }, [activeSlide.category, onActiveCategoryChange])

  useEffect(() => {
    const timer = window.setInterval(() => {
      setActiveIndex((current) => (current + 1) % slides.length)
    }, 6500)

    return () => window.clearInterval(timer)
  }, [])

  const showPrevious = () => {
    setActiveIndex((current) => (current - 1 + slides.length) % slides.length)
  }

  const showNext = () => {
    setActiveIndex((current) => (current + 1) % slides.length)
  }

  const handleTouchStart = (event: TouchEvent<HTMLDivElement>) => {
    touchStartX.current = event.touches[0]?.clientX ?? null
  }

  const handleTouchEnd = (event: TouchEvent<HTMLDivElement>) => {
    if (touchStartX.current === null) return
    const distance = (event.changedTouches[0]?.clientX ?? touchStartX.current) - touchStartX.current
    if (Math.abs(distance) > 45) {
      if (distance < 0) showNext()
      else showPrevious()
    }
    touchStartX.current = null
  }

  return (
    <section
      aria-label="Featured shopping collections"
      className={`relative isolate overflow-hidden transition-colors duration-700 ${activeSlide.background}`}
      onTouchStart={handleTouchStart}
      onTouchEnd={handleTouchEnd}
    >
      <div className="pointer-events-none absolute -right-28 top-8 -z-10 h-[39rem] w-[39rem] rounded-full border border-white/80" />
      <div className="pointer-events-none absolute right-[8%] top-20 -z-10 h-[30rem] w-[30rem] rounded-full border border-white/70" />

      <div className="mx-auto grid max-w-[1500px] items-center gap-2 px-5 pb-7 pt-12 sm:px-8 sm:pt-14 lg:min-h-[405px] lg:grid-cols-[0.78fr_1.22fr] lg:px-10 lg:pb-5 lg:pt-8">
        <div key={activeSlide.category} className="hero-slide-enter relative z-10 max-w-[610px]">
          <p className="text-[11px] font-extrabold uppercase tracking-[0.28em] text-[#4e4b5b]">
            {activeSlide.eyebrow}
          </p>
          <h1 className="mt-4 text-[clamp(3.1rem,6.2vw,5.25rem)] font-semibold leading-[0.96] tracking-[-0.075em] text-[#20202a]">
            {activeSlide.headline}
            <span className="mt-1 block bg-gradient-to-r from-violet-600 via-fuchsia-600 to-rose-500 bg-clip-text font-bold italic text-transparent">
              {activeSlide.accent}
            </span>
          </h1>
          <p className="mt-5 max-w-[560px] text-base leading-7 text-[#555361] sm:text-[17px] sm:leading-7">
            {activeSlide.description}
          </p>
          <div className="mt-7 flex flex-wrap gap-3">
            <Link
              to={`/products?category=${encodeURIComponent(categoryFor(activeSlide.category))}`}
              className="group inline-flex min-h-[50px] items-center gap-3 rounded-full bg-[#09090c] px-7 py-3.5 text-sm font-bold text-white shadow-[0_12px_28px_rgba(25,22,35,0.2)] transition duration-300 hover:-translate-y-0.5 hover:bg-[#24232d]"
            >
              <PackageCheck size={17} />
              Shop {activeSlide.category}
              <ArrowRight size={17} className="transition-transform group-hover:translate-x-1" />
            </Link>
            <Link
              to={`/products?category=${encodeURIComponent(categoryFor(activeSlide.category))}`}
              className="inline-flex min-h-[50px] items-center gap-2 rounded-full border border-white/90 bg-white/85 px-7 py-3.5 text-sm font-bold text-[#17171c] shadow-sm backdrop-blur transition hover:-translate-y-0.5 hover:bg-white"
            >
              Explore all <ArrowRight size={16} />
            </Link>
          </div>
          <div className="mt-7 flex flex-wrap items-center gap-x-7 gap-y-2 text-xs font-medium text-[#625f6c]">
            <span className="inline-flex items-center gap-2"><CheckCircle2 size={15} className="text-emerald-600" /> Curated everyday essentials</span>
            <span className="inline-flex items-center gap-2"><ShieldCheck size={15} className="text-violet-600" /> Secure customer accounts</span>
          </div>
        </div>

        <div className="relative mx-auto flex min-h-[285px] w-full max-w-[850px] items-center justify-center sm:min-h-[350px] lg:min-h-[405px]">
          <img
            key={activeSlide.image}
            src={activeSlide.image}
            alt={activeSlide.imageAlt}
            className="hero-slide-image relative z-10 h-full max-h-[405px] w-full rounded-[1.25rem] object-cover object-center shadow-[0_18px_50px_rgba(44,34,58,0.10)]"
          />
          <div className="absolute bottom-[1%] left-[25%] z-20 max-w-[70%] rounded-full border border-white/80 bg-white/85 px-5 py-2.5 text-center text-[11px] font-semibold text-[#575362] shadow-lg backdrop-blur-xl">
            {activeSlide.caption}
          </div>

          <div className="absolute bottom-[13%] right-[3%] z-30 flex items-center gap-2 rounded-full border border-white/70 bg-white/65 px-3 py-2 shadow-lg backdrop-blur-xl" aria-label="Choose featured slide">
            {slides.map((slide, index) => (
              <button
                key={slide.category}
                type="button"
                aria-label={`Show ${slide.category} slide`}
                aria-pressed={activeIndex === index}
                onClick={() => setActiveIndex(index)}
                className={`h-2.5 rounded-full transition-all duration-300 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-3 focus-visible:outline-violet-600 ${activeIndex === index ? 'w-7 bg-[#17171c]' : 'w-2.5 bg-[#aaa6b4] hover:bg-[#625f6c]'}`}
              />
            ))}
          </div>
        </div>
      </div>

      <Link
        to={`/products?category=${encodeURIComponent(categoryFor(activeSlide.category))}`}
        aria-label={`Open ${activeSlide.category} category`}
        className="absolute inset-0 z-20"
      />

    </section>
  )
}

export default HeroCarousel
