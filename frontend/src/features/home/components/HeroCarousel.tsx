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
  accentClass: string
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
    accentClass: 'from-violet-700 via-fuchsia-600 to-purple-500',
    description: 'Discover smarter tech, everyday gadgets and accessories that make life a little easier.',
    image: electronicsImage,
    imageAlt: 'Laptops, headphones, smartphone and everyday electronics',
    caption: 'Latest gadgets for work, play and more.',
    background: 'bg-[radial-gradient(ellipse_at_75%_42%,rgba(205,177,245,0.48),transparent_42%),linear-gradient(110deg,#fbf9ff_0%,#f0e8fb_58%,#f9efff_100%)]',
  },
  {
    category: 'Fashion',
    eyebrow: 'Trendy styles for everyone',
    headline: 'Style that speaks,',
    accent: 'your way.',
    accentClass: 'from-fuchsia-700 via-pink-600 to-rose-500',
    description: 'Explore the latest fashion – clothing, footwear, accessories and more for every occasion.',
    image: fashionImage,
    imageAlt: 'Fashion collection featuring clothing, footwear and accessories',
    caption: 'New styles for every season.',
    background: 'bg-[radial-gradient(ellipse_at_75%_42%,rgba(255,190,202,0.55),transparent_43%),linear-gradient(110deg,#fff8fa_0%,#f8e8ef_58%,#fff1ed_100%)]',
  },
  {
    category: 'Groceries',
    eyebrow: 'Fresh from the farm',
    headline: 'Daily groceries,',
    accent: 'always fresh.',
    accentClass: 'from-green-800 via-emerald-600 to-lime-600',
    description: 'From fresh fruits & vegetables to pantry staples and household essentials – all in one place.',
    image: groceriesImage,
    imageAlt: 'Fresh fruits, vegetables and grocery essentials',
    caption: 'Farm-fresh picks, delivered to you.',
    background: 'bg-[radial-gradient(ellipse_at_75%_42%,rgba(181,220,178,0.58),transparent_43%),linear-gradient(110deg,#f8fcf4_0%,#eaf3e5_58%,#f8f7e9_100%)]',
  },
  {
    category: 'Home & Kitchen',
    eyebrow: 'Make your house a home',
    headline: 'Make room for',
    accent: 'better living.',
    accentClass: 'from-amber-800 via-orange-700 to-amber-600',
    description: 'Find thoughtful home comforts, kitchen favourites and little upgrades for every space.',
    image: homeKitchenImage,
    imageAlt: 'Warm home interior, kitchen appliances and decor',
    caption: 'Comfort, function & style – for every room.',
    background: 'bg-[radial-gradient(ellipse_at_75%_42%,rgba(226,197,165,0.58),transparent_43%),linear-gradient(110deg,#fcf8f2_0%,#f3e8dc_58%,#fff7ee_100%)]',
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

  const handleTouchStart = (event: TouchEvent<HTMLElement>) => {
    touchStartX.current = event.touches[0]?.clientX ?? null
  }

  const handleTouchEnd = (event: TouchEvent<HTMLElement>) => {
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
      className={`relative isolate overflow-hidden ${activeSlide.background}`}
      onTouchStart={handleTouchStart}
      onTouchEnd={handleTouchEnd}
    >
      <div className="pointer-events-none absolute -right-28 top-8 -z-10 h-[39rem] w-[39rem] rounded-full border border-white/80" />
      <div className="pointer-events-none absolute right-[8%] top-20 -z-10 h-[30rem] w-[30rem] rounded-full border border-white/70" />

      <div className="relative mx-auto grid min-h-[570px] max-w-[1500px] items-center gap-2 px-5 pb-8 pt-10 sm:px-8 lg:min-h-[390px] lg:grid-cols-[0.82fr_1.18fr] lg:px-10 lg:py-5">
        <div key={activeSlide.category} className="hero-slide-enter relative z-20 max-w-[610px] lg:py-8">
          <p className="text-[11px] font-extrabold uppercase tracking-[0.28em] text-[#4e4b5b]">
            {activeSlide.eyebrow}
          </p>
          <h1 className="mt-4 text-[clamp(2.8rem,5.5vw,5rem)] font-semibold leading-[0.96] tracking-[-0.075em] text-[#20202a]">
            {activeSlide.headline}
            <span className={`mt-1 block bg-gradient-to-r ${activeSlide.accentClass} bg-clip-text font-bold italic text-transparent`}>
              {activeSlide.accent}
            </span>
          </h1>
          <p className="mt-5 max-w-[500px] text-sm leading-6 text-[#555361] sm:text-base sm:leading-7">
            {activeSlide.description}
          </p>
          <div className="mt-7 flex flex-wrap gap-3">
            <Link
              to={`/products?category=${encodeURIComponent(categoryFor(activeSlide.category))}`}
              className="group inline-flex min-h-[48px] items-center gap-3 rounded-full bg-[#09090c] px-6 py-3 text-sm font-bold text-white shadow-[0_12px_28px_rgba(25,22,35,0.2)] transition duration-300 hover:-translate-y-0.5 hover:bg-[#24232d]"
            >
              <PackageCheck size={17} />
              Shop {activeSlide.category}
              <ArrowRight size={17} className="transition-transform group-hover:translate-x-1" />
            </Link>
            <Link
              to={`/products?category=${encodeURIComponent(categoryFor(activeSlide.category))}`}
              className="inline-flex min-h-[48px] items-center gap-2 rounded-full border border-white/90 bg-white/85 px-6 py-3 text-sm font-bold text-[#17171c] shadow-sm backdrop-blur transition hover:-translate-y-0.5 hover:bg-white"
            >
              Explore deals <ArrowRight size={16} />
            </Link>
          </div>
          <div className="mt-6 flex flex-wrap items-center gap-x-6 gap-y-2 text-[11px] font-medium text-[#625f6c]">
            <span className="inline-flex items-center gap-2"><CheckCircle2 size={15} className="text-emerald-600" /> Curated {activeSlide.category.toLowerCase()} collections</span>
            <span className="inline-flex items-center gap-2"><ShieldCheck size={15} className="text-violet-600" /> Secure customer accounts</span>
          </div>
        </div>

        <div className="relative mx-auto flex min-h-[245px] w-full max-w-[850px] items-center justify-center sm:min-h-[300px] lg:min-h-[350px]">
          <img
            key={activeSlide.image}
            src={activeSlide.image}
            alt={activeSlide.imageAlt}
            className="hero-slide-image relative z-10 h-[245px] w-full object-contain object-center sm:h-[300px] lg:h-[350px] lg:object-cover"
          />
          <div className="absolute bottom-2 left-1/2 z-30 max-w-[85%] -translate-x-1/2 rounded-full border border-white/80 bg-white/90 px-5 py-2.5 text-center text-[11px] font-semibold text-[#575362] shadow-lg backdrop-blur-xl sm:bottom-3 sm:left-auto sm:right-[4%] sm:translate-x-0">
            {activeSlide.caption}
          </div>

          <div className="absolute bottom-3 right-3 z-40 flex items-center gap-2 rounded-full border border-white/70 bg-white/75 px-3 py-2 shadow-lg backdrop-blur-xl sm:bottom-4" aria-label="Choose featured slide">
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
    </section>
  )
}

export default HeroCarousel
