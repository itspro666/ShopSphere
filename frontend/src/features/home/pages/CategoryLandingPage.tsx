import { useState } from 'react'
import {
  Apple,
  ArrowRight,
  ArrowUpRight,
  BookOpen,
  Camera,
  CarFront,
  CheckCircle2,
  Cpu,
  Dumbbell,
  Gamepad2,
  Headphones,
  House,
  Package,
  ShieldCheck,
  Shirt,
  Sparkles,
  Truck,
} from 'lucide-react'
import type { LucideIcon } from 'lucide-react'
import { Link, useParams } from 'react-router-dom'
import { useProducts } from '../../products/hooks/useProducts'
import { useCategories } from '../../products/hooks/useCategories'
import ProductGrid from '../../products/components/ProductGrid'
import './CategoryLandingPage.css'

import electronicsImage from '../../../assets/collection-electronics.jpg'
import fashionImage from '../../../assets/collection-fashion.jpg'
import groceriesImage from '../../../assets/collection-groceries.jpg'
import homeKitchenImage from '../../../assets/collection-home-kitchen.jpg'

type CategoryTheme = {
  eyebrow: string
  headline: string
  accent: string
  description: string
  image?: string
  imageAlt?: string
  caption: string
  primary: string
  note: string
  subheading: string
  palette: string
  chips: string[]
}

const categoryThemes: Record<string, CategoryTheme> = {
  electronics: {
    eyebrow: 'THE TECHNOLOGY EDIT',
    headline: 'Make room for',
    accent: 'what’s next.',
    description: 'Discover smart devices, everyday essentials and thoughtful tech that keeps work, play and everything between moving.',
    image: electronicsImage,
    imageAlt: 'Electronics and technology collection',
    caption: 'Good tech. Better everyday.',
    primary: 'Explore electronics',
    note: 'Technology, thoughtfully selected.',
    subheading: 'From everyday upgrades to the gear you have been waiting for.',
    palette: 'electronics',
    chips: ['Smartphones', 'Laptops', 'Audio', 'Wearables', 'Accessories'],
  },
  fashion: {
    eyebrow: 'THE STYLE EDIT',
    headline: 'Wear what feels',
    accent: 'like you.',
    description: 'Find new-season clothing, footwear and accessories made for personal style, everyday comfort and standout moments.',
    image: fashionImage,
    imageAlt: 'Fashion collection and seasonal style',
    caption: 'A little more you, every day.',
    primary: 'Explore fashion',
    note: 'A fresh take on everyday style.',
    subheading: 'Discover pieces that make getting dressed feel effortless.',
    palette: 'fashion',
    chips: ['Men', 'Women', 'Footwear', 'Bags', 'Accessories'],
  },
  groceries: {
    eyebrow: 'THE FRESH MARKET',
    headline: 'Good days start',
    accent: 'with good food.',
    description: 'Stock up on everyday pantry favourites, fresh picks and household essentials for a happier, easier routine.',
    image: groceriesImage,
    imageAlt: 'Fresh groceries and everyday food essentials',
    caption: 'Fresh picks for your table.',
    primary: 'Shop groceries',
    note: 'Everyday essentials, made simple.',
    subheading: 'From pantry staples to little things that make home run smoothly.',
    palette: 'groceries',
    chips: ['Fruits & vegetables', 'Staples', 'Snacks', 'Beverages', 'Household'],
  },
  'home-and-kitchen': {
    eyebrow: 'THE HOME EDIT',
    headline: 'Make every corner',
    accent: 'feel like home.',
    description: 'Explore useful kitchen tools, home décor and everyday comforts that bring warmth, function and personality to your space.',
    image: homeKitchenImage,
    imageAlt: 'Home and kitchen collection',
    caption: 'Small details. Beautiful spaces.',
    primary: 'Explore home & kitchen',
    note: 'Thoughtful finds for better living.',
    subheading: 'Practical favourites and finishing touches for every room.',
    palette: 'home',
    chips: ['Cookware', 'Appliances', 'Dining', 'Storage', 'Home décor'],
  },
  books: {
    eyebrow: 'THE READING ROOM',
    headline: 'Turn the page',
    accent: 'to something new.',
    description: 'Find stories to get lost in, ideas to grow with and books worth keeping close, from timeless reads to new discoveries.',
    caption: 'A new favourite is waiting.',
    primary: 'Explore books',
    note: 'For curious minds and quiet moments.',
    subheading: 'Browse your next page-turner, big idea or thoughtful gift.',
    palette: 'books',
    chips: ['Fiction', 'Non-fiction', 'Business', 'Self-help', 'Children'],
  },
  'personal-care': {
    eyebrow: 'THE SELF-CARE EDIT',
    headline: 'A little care',
    accent: 'goes a long way.',
    description: 'Discover everyday personal-care essentials and feel-good favourites for routines that work for you.',
    caption: 'Make time for your everyday.',
    primary: 'Explore personal care',
    note: 'Everyday care, considered.',
    subheading: 'Simple essentials for the routines that make you feel your best.',
    palette: 'care',
    chips: ['Skin care', 'Hair care', 'Bath & body', 'Grooming', 'Wellness'],
  },
  'sports-and-fitness': {
    eyebrow: 'THE ACTIVE EDIT',
    headline: 'Find your pace.',
    accent: 'Then go further.',
    description: 'Gear up for movement, training and weekends outdoors with practical picks for every kind of active day.',
    caption: 'Made for your next move.',
    primary: 'Explore sports & fitness',
    note: 'A better day starts in motion.',
    subheading: 'Discover equipment and everyday essentials for an active life.',
    palette: 'sports',
    chips: ['Fitness', 'Outdoor', 'Training', 'Cycling', 'Accessories'],
  },
  'toys-games': {
    eyebrow: 'THE PLAYFUL EDIT',
    headline: 'Make more room',
    accent: 'for play.',
    description: 'Bring home creative toys, games and little surprises for curious minds, family time and memorable moments.',
    caption: 'Big smiles start here.',
    primary: 'Explore toys & games',
    note: 'Good times, one game at a time.',
    subheading: 'Find something fun for every age and every kind of player.',
    palette: 'toys',
    chips: ['Building sets', 'Board games', 'Puzzles', 'Creative play', 'Outdoor toys'],
  },
  automotive: {
    eyebrow: 'THE ROAD READY EDIT',
    headline: 'Make every trip',
    accent: 'a better one.',
    description: 'Explore useful accessories and everyday essentials for your vehicle, your commute and the open road.',
    caption: 'Ready for the road ahead.',
    primary: 'Explore automotive',
    note: 'Useful upgrades for every journey.',
    subheading: 'Practical accessories to keep you prepared and moving.',
    palette: 'automotive',
    chips: ['Car accessories', 'Bike accessories', 'Care', 'Travel', 'Essentials'],
  },
}

const categoryIcons: Record<string, LucideIcon> = {
  electronics: Cpu,
  audio: Headphones,
  books: BookOpen,
  fashion: Shirt,
  groceries: Apple,
  'home-and-kitchen': House,
  'personal-care': Sparkles,
  'sports-and-fitness': Dumbbell,
  'toys-games': Gamepad2,
  automotive: CarFront,
  accessories: Camera,
}

const fallbackTheme: CategoryTheme = {
  eyebrow: 'THE SHOPSPHERE COLLECTION',
  headline: 'Discover something',
  accent: 'worth keeping.',
  description: 'Explore useful finds, everyday favourites and new discoveries from across the ShopSphere marketplace.',
  caption: 'Something good is waiting.',
  primary: 'Explore collection',
  note: 'Good finds for every day.',
  subheading: 'Browse the collection and find your next favourite.',
  palette: 'general',
  chips: ['Popular picks', 'New arrivals', 'Everyday essentials', 'Gifts'],
}

const slugify = (value: string) => value
  .toLowerCase()
  .trim()
  .replace(/&/g, 'and')
  .replace(/[^a-z0-9]+/g, '-')
  .replace(/^-|-$/g, '')

type CategoryLandingPageProps = {
  category?: string
}

function CategoryLandingPage({ category: routeCategory }: CategoryLandingPageProps) {
  const { slug } = useParams<{ slug: string }>()
  const [failedHeroImage, setFailedHeroImage] = useState<string | null>(null)
  const { data: categories = [], isLoading: categoriesLoading } = useCategories()
  const rawSlug = slugify(routeCategory ?? slug ?? '')
  const requestedSlug = rawSlug === 'home-kitchen' ? 'home-and-kitchen' : rawSlug
  const actualCategory = categories.find((item) => slugify(item) === requestedSlug)
    ?? (rawSlug === 'home-kitchen' ? 'Home & Kitchen' : routeCategory)
    ?? (slug ? slug.replace(/-/g, ' ').replace(/\b\w/g, (letter) => letter.toUpperCase()) : 'Shop all')
  const theme = categoryThemes[slugify(actualCategory)] ?? fallbackTheme
  const { data: products = [], isLoading, isError, refetch } = useProducts({ category: actualCategory })
  const availableProducts = products.filter((product) => product.availableStock > 0)
  const heroImage = theme.image ?? products.find((product) => product.imageUrl)?.imageUrl ?? null
  const heroImageFailed = Boolean(heroImage && failedHeroImage === heroImage)
  const HeroIcon = categoryIcons[requestedSlug] ?? Package

  return (
    <main className={`category-store category-store--${theme.palette} min-h-screen`}>
      <section className="category-hero-wrap">
        <div className="category-hero" aria-labelledby="category-title">
          <div className="category-hero-copy">
            <p className="category-eyebrow"><span />{theme.eyebrow}</p>
            <p className="category-breadcrumb"><Link to="/">Home</Link><span>/</span>{actualCategory}</p>
            <h1 id="category-title">{theme.headline}<span>{theme.accent}</span></h1>
            <p className="category-description">{theme.description}</p>
            <div className="category-actions">
              <Link to={`/products?category=${encodeURIComponent(actualCategory)}`} className="category-primary">
                {theme.primary}<ArrowRight size={17} />
              </Link>
              <Link to={`/products?category=${encodeURIComponent(actualCategory)}`} className="category-secondary">
                View collection<ArrowUpRight size={16} />
              </Link>
            </div>
            <div className="category-benefits">
              <span><Truck size={16} /> Delivery across India</span>
              <span><ShieldCheck size={16} /> Secure shopping</span>
              <span><CheckCircle2 size={16} /> Easy returns</span>
            </div>
          </div>
          <div className="category-hero-visual">
            <div className="category-visual-glow" />
            <div className={`category-visual-frame${!heroImage || heroImageFailed ? ' category-visual-frame--empty' : !theme.image ? ' category-visual-frame--product' : ''}`}>
              {heroImage && !heroImageFailed ? (
                <img
                  src={heroImage}
                  alt={theme.imageAlt ?? `${actualCategory} products`}
                  loading="eager"
                  decoding="async"
                  onError={() => setFailedHeroImage(heroImage)}
                />
              ) : (
                <div className="category-artwork-fallback" role="img" aria-label={`${actualCategory} collection illustration`}>
                  <span className="category-artwork-orbit" />
                  <span className="category-artwork-icon"><HeroIcon size={92} strokeWidth={1.15} /></span>
                  <span className="category-artwork-name">{actualCategory}</span>
                  <span className="category-artwork-caption">A collection worth exploring</span>
                </div>
              )}
            </div>
            <div className="category-image-caption"><Sparkles size={15} />{theme.caption}</div>
            <span className="category-visual-index">SHOPSPHERE / {theme.palette.toUpperCase()}</span>
          </div>
        </div>
      </section>

      <section className="category-discovery">
        <div className="category-discovery-heading">
          <div>
            <p className="category-eyebrow">EXPLORE THE EDIT</p>
            <h2>{theme.note}</h2>
            <p>{theme.subheading}</p>
          </div>
          <span className="category-count">{categoriesLoading ? 'Loading catalogue' : `${products.length} items in this collection`}</span>
        </div>
        <div className="category-discovery-chips" aria-label={`${actualCategory} highlights`}>
          {theme.chips.map((chip, index) => (
            <Link key={chip} to={`/products?category=${encodeURIComponent(actualCategory)}&q=${encodeURIComponent(chip)}`}>
              <span>0{index + 1}</span>{chip}<ArrowUpRight size={14} />
            </Link>
          ))}
        </div>
      </section>

      <section className="category-products" aria-label={`${actualCategory} products`}>
        <div className="category-products-heading">
          <div>
            <p className="category-eyebrow">THE COLLECTION</p>
            <h2>Explore {actualCategory}</h2>
            <p>{isLoading ? 'Finding the latest products…' : `${availableProducts.length} products currently in stock`}</p>
          </div>
          <Link to={`/products?category=${encodeURIComponent(actualCategory)}`}>View full collection<ArrowRight size={16} /></Link>
        </div>

        {isLoading && <div className="category-state">Curating the latest {actualCategory.toLowerCase()}…</div>}
        {isError && !isLoading && (
          <div className="category-state category-state--error">
            <p>We couldn't load this collection right now.</p>
            <button type="button" onClick={() => refetch()}>Try again</button>
          </div>
        )}
        {!isLoading && !isError && availableProducts.length > 0 && <ProductGrid products={availableProducts} />}
        {!isLoading && !isError && availableProducts.length === 0 && (
          <div className="category-state">New {actualCategory.toLowerCase()} products will appear here as soon as they are added to the catalogue.</div>
        )}
      </section>
    </main>
  )
}

export default CategoryLandingPage
