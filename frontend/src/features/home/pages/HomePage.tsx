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
import { Link } from 'react-router-dom'
import { useAuth } from '../../auth/AuthContext'
import { useProducts } from '../../products/hooks/useProducts'
import { useCategories } from '../../products/hooks/useCategories'
import ProductGrid from '../../products/components/ProductGrid'
import './HomePage.css'

import electronicsImage from '../../../assets/collection-electronics.jpg'
import fashionImage from '../../../assets/collection-fashion.jpg'
import groceriesImage from '../../../assets/collection-groceries.jpg'
import homeKitchenImage from '../../../assets/collection-home-kitchen.jpg'

const categoryImages: Record<string, string> = {
  electronics: electronicsImage,
  fashion: fashionImage,
  groceries: groceriesImage,
  'home-and-kitchen': homeKitchenImage,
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
  'toys-and-games': Gamepad2,
  automotive: CarFront,
  accessories: Camera,
}

const slugify = (value: string) => value.toLowerCase().trim().replace(/&/g, 'and').replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '')

function HomePage() {
  const { user, isAuthenticated } = useAuth()
  const { data: products = [], isLoading, isError } = useProducts()
  const hour = new Date().getHours()
  const timeGreeting = hour < 12 ? 'Good morning' : hour < 17 ? 'Good afternoon' : 'Good evening'
  const firstName = user?.name?.trim().split(/\s+/)[0]
  const { data: categories = [] } = useCategories()

  const categoryCards = categories.map((label) => {
    const slug = slugify(label)
    const categoryProducts = products.filter((product) => slugify(product.category) === slug)
    const image = categoryImages[slug] ?? categoryProducts.find((product) => product.imageUrl)?.imageUrl ?? null
    const Icon = categoryIcons[slug] ?? Package
    return { label, slug, image, Icon, count: categoryProducts.length }
  })

  const featuredProducts = products.filter((product) => product.availableStock > 0).slice(0, 8)

  return (
    <main className="shopsphere-home">
      <section className="home-showcase" aria-labelledby="home-showcase-title">
        <div className="home-showcase-copy">
          {isAuthenticated && firstName && (
            <p className="home-personal-greeting" aria-live="polite">
              {timeGreeting}, <span>{firstName}</span>
            </p>
          )}
          <p className="home-showcase-kicker"><span /> THE SHOPSPHERE EDIT</p>
          <h1 id="home-showcase-title">Everything you love,<br /><em>in one place.</em></h1>
          <p className="home-showcase-description">Shop top finds, everyday essentials and new discoveries across a marketplace made for the way you live.</p>
          <div className="home-showcase-actions">
            <Link to="/products" className="home-showcase-primary">Explore collection <ArrowRight size={17} /></Link>
            <Link to="/products" className="home-showcase-secondary">Discover more <ArrowUpRight size={16} /></Link>
          </div>
          <div className="home-showcase-benefits">
            <span><Truck size={16} /> Delivery across India</span>
            <span><ShieldCheck size={16} /> Secure payments</span>
            <span><CheckCircle2 size={16} /> Easy returns</span>
          </div>
        </div>

        <div className="home-showcase-visual" aria-label="ShopSphere fashion, electronics, grocery and home collections">
          <div className="home-showcase-glow" />
          <div className="home-showcase-main-image"><img src={fashionImage} alt="New-season fashion collection" /></div>
          <div className="home-showcase-float home-showcase-float--top"><img src={electronicsImage} alt="Electronics collection" /></div>
          <div className="home-showcase-float home-showcase-float--left"><img src={groceriesImage} alt="Fresh grocery collection" /></div>
          <div className="home-showcase-float home-showcase-float--right"><img src={homeKitchenImage} alt="Home and kitchen collection" /></div>
          <div className="home-showcase-deal"><Sparkles size={15} /><span>Good finds<br />start here</span></div>
          <span className="home-showcase-orbit-label">DISCOVER YOUR EVERYDAY</span>
        </div>
      </section>

      <section className="home-category-section" aria-labelledby="home-category-title">
        <div className="home-category-heading">
          <div>
            <p className="home-section-kicker">FIND YOUR NEXT FAVOURITE</p>
            <h2 id="home-category-title">Shop by category</h2>
          </div>
          <Link to="/products" className="home-section-link">Shop all <ArrowRight size={16} /></Link>
        </div>
        {categoryCards.length > 0 ? (
          <div className="home-category-rail">
            {categoryCards.map(({ label, slug, image, Icon, count }) => (
              <Link key={slug} to={`/category/${slug}`} className="home-category-pill">
                <span className="home-category-thumb">
                  {image ? <img src={image} alt="" loading="lazy" /> : <Icon size={25} strokeWidth={1.7} aria-hidden="true" />}
                </span>
                <span className="home-category-label">{label}<small>{count > 0 ? `${count} items` : 'Explore collection'}</small></span>
                <ArrowUpRight className="home-category-pill-arrow" size={15} />
              </Link>
            ))}
          </div>
        ) : (
          <div className="home-category-loading">Loading collections…</div>
        )}
      </section>

      <section className="home-featured-section">
        <div className="home-section-heading">
          <div>
            <p className="home-section-kicker">PICKED FROM THE CATALOGUE</p>
            <h2>Popular finds, picked for you.</h2>
            <p>Explore products across the ShopSphere marketplace.</p>
          </div>
          <Link to="/products" className="home-section-link">View all products <ArrowRight size={17} /></Link>
        </div>
        {isLoading && <div className="home-products-state">Finding something good for you…</div>}
        {isError && <div className="home-products-state">The catalogue is temporarily unavailable. Please try again shortly.</div>}
        {!isLoading && !isError && featuredProducts.length > 0 && <div className="home-featured-grid"><ProductGrid products={featuredProducts} /></div>}
        {!isLoading && !isError && featuredProducts.length === 0 && <div className="home-products-state">New products will appear here as soon as they are added to the catalogue.</div>}
      </section>

      <section className="home-bottom-note">
        <p>YOUR EVERYDAY MARKETPLACE</p>
        <h2>Find something<br /><em>you’ll love.</em></h2>
        <Link to="/products">Explore ShopSphere <ArrowRight size={17} /></Link>
      </section>
    </main>
  )
}

export default HomePage
