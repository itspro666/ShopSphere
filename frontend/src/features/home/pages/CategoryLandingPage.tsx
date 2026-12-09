import { ArrowRight, CheckCircle2, ShieldCheck, Sparkles } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useProducts } from '../../products/hooks/useProducts'
import { useCategories } from '../../products/hooks/useCategories'
import ProductGrid from '../../products/components/ProductGrid'
import './CategoryLandingPage.css'

import electronicsImage from '../../../assets/collection-electronics.jpg'
import fashionImage from '../../../assets/collection-fashion.jpg'
import groceriesImage from '../../../assets/collection-groceries.jpg'
import homeKitchenImage from '../../../assets/collection-home-kitchen.jpg'

export type StorefrontCategory = 'electronics' | 'fashion' | 'groceries' | 'home-kitchen'

const storefronts = {
  electronics: {
    name: 'Electronics',
    eyebrow: 'TECHNOLOGY FOR EVERY DAY',
    headline: 'Find your next',
    accent: 'good thing.',
    description: 'Discover smarter tech, everyday gadgets and accessories that make life a little easier.',
    image: electronicsImage,
    imageAlt: 'Electronics collection for work, play and everyday life',
    caption: 'Latest gadgets for work, play and more.',
    primary: 'Shop Electronics',
    secondary: 'Explore deals',
    benefitOne: 'Curated everyday essentials',
    benefitTwo: 'Secure customer accounts',
    theme: 'electronics',
    note: 'Smart picks for everyday life',
    subheading: 'Technology that keeps you moving.',
  },
  fashion: {
    name: 'Fashion',
    eyebrow: 'TRENDY STYLES FOR EVERYONE',
    headline: 'Style that speaks,',
    accent: 'your way.',
    description: 'Explore the latest fashion — clothing, footwear, accessories and more for every occasion.',
    image: fashionImage,
    imageAlt: 'Fashion collection of clothing, footwear and accessories',
    caption: 'New styles for every season.',
    primary: 'Shop Fashion',
    secondary: 'Explore deals',
    benefitOne: 'Curated fashion collections',
    benefitTwo: 'Styles for every occasion',
    theme: 'fashion',
    note: 'Find your everyday look',
    subheading: 'Fresh looks. Personal style. New favourites.',
  },
  groceries: {
    name: 'Groceries',
    eyebrow: 'FRESH FROM THE FARM',
    headline: 'Daily groceries,',
    accent: 'always fresh.',
    description: 'From fresh fruits and vegetables to pantry staples and household essentials — all in one place.',
    image: groceriesImage,
    imageAlt: 'Fresh fruits, vegetables and grocery essentials',
    caption: 'Farm-fresh picks, delivered to you.',
    primary: 'Shop Groceries',
    secondary: 'Explore all',
    benefitOne: 'Fresh & quality assured',
    benefitTwo: 'Everyday pantry essentials',
    theme: 'groceries',
    note: 'Good food, made simple',
    subheading: 'Fresh picks for your everyday table.',
  },
  'home-kitchen': {
    name: 'Home & Kitchen',
    eyebrow: 'MAKE YOUR HOUSE A HOME',
    headline: 'Make room for',
    accent: 'better living.',
    description: 'Find thoughtful home comforts, kitchen favourites and little upgrades for every space.',
    image: homeKitchenImage,
    imageAlt: 'Warm living room, home decor and kitchen essentials',
    caption: 'Comfort, function & style — for every room.',
    primary: 'Shop Home & Kitchen',
    secondary: 'Explore all',
    benefitOne: 'Curated home essentials',
    benefitTwo: 'Comfort meets function',
    theme: 'home',
    note: 'Little upgrades, lovely spaces',
    subheading: 'Thoughtful finds for every corner of home.',
  },
} as const

type CategoryLandingPageProps = {
  category: StorefrontCategory
}

function CategoryLandingPage({ category }: CategoryLandingPageProps) {
  const store = storefronts[category]
  const { data: categories = [] } = useCategories()
  const actualCategory = categories.find((item) => item.toLowerCase() === store.name.toLowerCase()) ?? store.name
  const { data: products = [], isLoading, isError, refetch } = useProducts({ category: actualCategory })
  const availableProducts = products.filter((product) => product.availableStock > 0)

  return (
    <div className={`category-store category-store--${store.theme} min-h-screen`}>
      <section className="category-hero-wrap">
        <div className="category-hero" aria-labelledby="category-title">
          <div className="category-hero-copy">
            <p className="category-eyebrow">{store.eyebrow}</p>
            <h1 id="category-title">
              {store.headline}
              <span>{store.accent}</span>
            </h1>
            <p className="category-description">{store.description}</p>
            <div className="category-actions">
              <Link to={`/products?category=${encodeURIComponent(actualCategory)}`} className="category-primary">
                {store.primary}<ArrowRight size={17} />
              </Link>
              <Link to={`/products?category=${encodeURIComponent(actualCategory)}`} className="category-secondary">
                {store.secondary}<ArrowRight size={16} />
              </Link>
            </div>
            <div className="category-benefits">
              <span><CheckCircle2 size={17} />{store.benefitOne}</span>
              <span><ShieldCheck size={17} />{store.benefitTwo}</span>
            </div>
          </div>
          <div className="category-hero-visual">
            <div className="category-orbit category-orbit--one" />
            <div className="category-orbit category-orbit--two" />
            <img src={store.image} alt={store.imageAlt} />
            <div className="category-image-caption"><Sparkles size={15} />{store.caption}</div>
          </div>
        </div>
      </section>

      <section className="category-collection-intro">
        <div>
          <p className="category-eyebrow">THE SHOPSPHERE EDIT</p>
          <h2>{store.note}</h2>
          <p>{store.subheading}</p>
        </div>
        <Link to={`/products?category=${encodeURIComponent(actualCategory)}`}>View all {store.name}<ArrowRight size={16} /></Link>
      </section>

      <section className="category-products" aria-label={`${store.name} products`}>
        <div className="category-products-heading">
          <div>
            <p className="category-eyebrow">CURATED FOR YOU</p>
            <h2>Explore {store.name}</h2>
            <p>{isLoading ? 'Finding the latest products…' : `${availableProducts.length} products available`}</p>
          </div>
          <Link to={`/products?category=${encodeURIComponent(actualCategory)}`}>Shop the collection<ArrowRight size={16} /></Link>
        </div>

        {isLoading && <div className="category-state">Loading the latest {store.name.toLowerCase()}…</div>}
        {isError && !isLoading && (
          <div className="category-state category-state--error">
            <p>We couldn't load this collection right now.</p>
            <button type="button" onClick={() => refetch()}>Try again</button>
          </div>
        )}
        {!isLoading && !isError && availableProducts.length > 0 && <ProductGrid products={availableProducts.slice(0, 8)} />}
        {!isLoading && !isError && availableProducts.length === 0 && (
          <div className="category-state">New {store.name.toLowerCase()} products will appear here as soon as they are added to the catalogue.</div>
        )}
      </section>
    </div>
  )
}

export default CategoryLandingPage
