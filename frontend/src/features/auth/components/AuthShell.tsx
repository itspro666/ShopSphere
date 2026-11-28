import { useEffect, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import {
    ShieldCheck,
    Sparkles,
    Truck,
    Crown,
    ShoppingBag,
    Zap,
} from 'lucide-react'

interface AuthShellProps {
    children: ReactNode
    eyebrow: string
    title: string
    description: string
    footer: ReactNode
    variant?: 'register' | 'login' | 'recovery'
    verification?: boolean
}

const panels = {
    register: {
        image: '/images/shopsphere-auth-left.jpg',
        headline: (
            <>
                Shop.
                <br />
                Discover.
                <br />
                <em>Verify.</em>
            </>
        ),
        copy: 'A better way to shop, discover and experience ShopSphere.',
    },

    login: {
        image:
            'https://images.unsplash.com/photo-1529139574466-a303027c1d8b?auto=format&fit=crop&w=1400&q=85',
        headline: (
            <>
                Welcome
                <br />
                <em>back.</em>
            </>
        ),
        copy: 'Your favourites, discoveries and personal shopping journey are waiting.',
    },

    recovery: {
        image:
            'https://images.unsplash.com/photo-1490481651871-ab68de25d43d?auto=format&fit=crop&w=1400&q=85',
        headline: (
            <>
                A fresh start
                <br />
                looks <em>good on you.</em>
            </>
        ),
        copy: 'A secure and straightforward way to get back to your ShopSphere account.',
    },
}

export default function AuthShell({
                                      children,
                                      eyebrow,
                                      title,
                                      description,
                                      footer,
                                      variant = 'login',
                                      verification = false,
                                  }: AuthShellProps) {
    const panel = panels[variant]

    useEffect(() => {
        const className = 'ss-email-verification-active'

        if (verification) {
            document.body.classList.add(className)
        } else {
            document.body.classList.remove(className)
        }

        return () => {
            document.body.classList.remove(className)
        }
    }, [verification])

    return (
        <main
            className={`ss-auth ${verification ? 'ss-auth-verification' : ''}`}
        >
            <section
                className={`ss-auth-card ${
                    verification ? 'ss-auth-card-verification' : ''
                }`}
            >
                <aside
                    className="ss-auth-visual"
                    style={{
                        backgroundImage: `
              linear-gradient(
                180deg,
                rgba(48,18,29,.12) 0%,
                rgba(48,18,29,.88) 100%
              ),
              url("${panel.image}")
            `,
                    }}
                >
                    <Link to="/" className="ss-auth-brand ss-auth-brand-light">
                        ShopSphere<span>.</span>
                    </Link>

                    <div className="ss-auth-story">
                        <span className="ss-kicker">THE SHOPSPHERE EDIT</span>

                        <h2>{panel.headline}</h2>

                        <p>{panel.copy}</p>

                        <div className="ss-auth-perks">
                            {verification ? (
                                <>
                  <span>
                    <ShieldCheck size={23} />
                    Secure Registration
                  </span>

                                    <span>
                    <Zap size={23} />
                    Quick Verification
                  </span>

                                    <span>
                    <ShoppingBag size={23} />
                    Shop with Confidence
                  </span>
                                </>
                            ) : (
                                <>
                  <span>
                    <Truck size={17} />
                    Thoughtful delivery
                  </span>

                                    <span>
                    <ShieldCheck size={17} />
                    Secure shopping
                  </span>

                                    <span>
                    <Crown size={17} />
                    Member privileges
                  </span>
                                </>
                            )}
                        </div>
                    </div>

                    <div className="ss-auth-visual-foot">
                        <Sparkles size={15} />
                        A little more personal. A lot more you.
                    </div>
                </aside>

                <div className="ss-auth-content">
                    {verification ? (
                        <div className="ss-verification-brand">
                            <Link to="/" className="ss-verification-logo">
                                <ShoppingBag size={25} strokeWidth={1.8} />
                            </Link>

                            <div className="ss-verification-brand-text">
                                <strong>ShopSphere</strong>
                                <span className="ss-verification-tagline">
                  A better way to shop
                </span>
                            </div>
                        </div>
                    ) : (
                        <Link
                            to="/"
                            className="ss-auth-brand ss-auth-brand-mobile"
                        >
                            ShopSphere<span>.</span>
                        </Link>
                    )}

                    <div className="ss-auth-heading">
                        {!verification && (
                            <span className="ss-kicker">{eyebrow}</span>
                        )}

                        <h1>{title}</h1>

                        {description && <p>{description}</p>}
                    </div>

                    {children}

                    <div className="ss-auth-footer">{footer}</div>

                    <p className="ss-auth-legal">
                        © {new Date().getFullYear()} ShopSphere. All rights reserved.
                    </p>
                </div>
            </section>
        </main>
    )
}