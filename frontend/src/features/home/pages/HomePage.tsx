import { ArrowRight, ArrowUpRight, CheckCircle2, ShieldCheck, Sparkles, Truck } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useProducts } from '../../products/hooks/useProducts'
import { useCategories } from '../../products/hooks/useCategories'
import ProductGrid from '../../products/components/ProductGrid'
import './HomePage.css'

import electronicsImage from '../../../assets/collection-electronics.jpg'
import fashionImage from '../../../assets/collection-fashion.jpg'
import groceriesImage from '../../../assets/collection-groceries.jpg'
import homeKitchenImage from '../../../assets/collection-home-kitchen.jpg'
import booksImage from '../../../assets/hero-products.jpg'

const categoryImages = {
  electronics: electronicsImage,
  fashion: fashionImage,
  groceries: groceriesImage,
  'home-kitchen': homeKitchenImage,
  books: booksImage,
}

const categoryNotes: Record<string, string> = {
  electronics: 'Smart picks for everyday life',
  fashion: 'Find your everyday look',
  groceries: 'Fresh picks for your table',
  'home-kitchen': 'Make space feel like home',
  books: 'Stories, ideas and new worlds',
  'personal-care': 'Everyday care, made simple',
  'sports-fitness': 'Gear up for your next move',
  'toys-games': 'Make more room for play',
  automotive: 'Ready for the road ahead',
}

const slugify = (value: string) => value.toLowerCase().trim().replace(/&/g, 'and').replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '')

function HomePage() {
  const { data: products, isLoading, isError } = useProducts()
  const { data: categories = [] } = useCategories()
  const categoryCards = categories.map((label, index) => {
    const slug = slugify(label)
    const imageKey = slug === 'home-and-kitchen' ? 'home-kitchen' : slug === 'sports-and-fitness' ? 'sports-fitness' : slug
    const image = categoryImages[imageKey as keyof typeof categoryImages] ?? booksImage
    const tone = ['electronics', 'fashion', 'groceries', 'home-kitchen'].includes(imageKey) ? `home-category-card--${imageKey === 'home-kitchen' ? 'home' : imageKey}` : 'home-category-card--other'
    return { label, note: categoryNotes[imageKey] ?? 'Discover something worth keeping', to: `/category/${slug}`, image, tone, number: String(index + 1).padStart(2, '0') }
  })
  const featuredProducts = (products ?? []).filter((product) => product.availableStock > 0).slice(0, 8)

  return (
    <main className="shopsphere-home">
      <section className="home-editorial-hero">
        <div className="home-editorial-copy">
          <p className="home-editorial-kicker"><span /> THE EVERYDAY EDITION</p>
          <h1>Good things<br />find their <em>way</em><br />to you.</h1>
          <p className="home-editorial-description">A little inspiration for every part of your day. Explore the things you love, all in one place.</p>
          <div className="home-editorial-actions">
            <Link to="/products" className="home-editorial-primary">Explore ShopSphere <ArrowRight size={17} /></Link>
            <Link to="/register" className="home-editorial-text-link">Discover more <ArrowUpRight size={16} /></Link>
          </div>
          <div className="home-editorial-proof">
            <span><CheckCircle2 size={16} /> Thoughtful everyday finds</span>
            <span><ShieldCheck size={16} /> Secure shopping experience</span>
          </div>
        </div>

        <div className="home-editorial-art" aria-label="Explore ShopSphere collections">
          <div className="home-art-orbit" />
          <div className="home-art-tile home-art-tile--large">
            <img src={fashionImage} alt="Fashion collection" />
            <span>STYLE, YOUR WAY</span>
          </div>
          <div className="home-art-tile home-art-tile--top">
            <img src={electronicsImage} alt="Everyday electronics" />
          </div>
          <div className="home-art-tile home-art-tile--bottom">
            <img src={groceriesImage} alt="Fresh groceries" />
          </div>
          <div className="home-art-tile home-art-tile--small">
            <img src={homeKitchenImage} alt="Home and kitchen collection" />
          </div>
          <div className="home-art-sticker"><Sparkles size={15} /> A good find is around the corner</div>
        </div>
        <div className="home-hero-index" aria-hidden="true">SHOPSPHERE / 001</div>
      </section>

      <section className="home-service-strip" aria-label="Shopping benefits">
        <div><Truck size={19} /><span><strong>Easy delivery</strong><small>Convenience to your door</small></span></div>
        <div><ShieldCheck size={19} /><span><strong>Shop with confidence</strong><small>Secure customer accounts</small></span></div>
        <div><Sparkles size={19} /><span><strong>Something for everyone</strong><small>A growing marketplace to explore</small></span></div>
      </section>

      <section className="home-collections-section">
        <div className="home-section-heading">
          <div>
            <p className="home-section-kicker">A WORLD OF GOOD FINDS</p>
            <h2>What are you in the mood for?</h2>
            <p>Explore every collection. Find your next favourite.</p>
          </div>
          <Link to="/products" className="home-section-link">Browse everything <ArrowUpRight size={17} /></Link>
        </div>
        <div className="home-category-grid">
          {categoryCards.map((category) => (
            <Link key={category.label} to={category.to} className={`home-category-card ${category.tone}`}>
              <img src={category.image} alt="" />
              <span className="home-category-shade" />
              <span className="home-category-number">{category.number} / COLLECTION</span>
              <span className="home-category-card-copy"><small>{category.note}</small><strong>{category.label}</strong></span>
              <span className="home-category-arrow"><ArrowUpRight size={19} /></span>
            </Link>
          ))}
        </div>
      </section>

      <section className="home-featured-section">
        <div className="home-section-heading">
          <div>
            <p className="home-section-kicker">PICKED FROM THE CATALOGUE</p>
            <h2>Worth a closer look.</h2>
            <p>Discover a few favourites from the ShopSphere collection.</p>
          </div>
          <Link to="/products" className="home-section-link">Shop all products <ArrowRight size={17} /></Link>
        </div>
        {isLoading && <div className="home-products-state">Finding something good for you…</div>}
        {isError && <div className="home-products-state">The catalogue is temporarily unavailable. Please try again shortly.</div>}
        {!isLoading && !isError && featuredProducts.length > 0 && <div className="home-featured-grid"><ProductGrid products={featuredProducts} /></div>}
        {!isLoading && !isError && featuredProducts.length === 0 && <div className="home-products-state">New products will appear here as soon as they are added to the catalogue.</div>}
      </section>

      <section className="home-bottom-note">
        <p>MAKE EVERYDAY A LITTLE MORE YOU</p>
        <h2>Find your next<br /><em>favourite thing.</em></h2>
        <Link to="/products">Explore the collection <ArrowRight size={17} /></Link>
      </section>
    </main>
  )
}

export default HomePage
