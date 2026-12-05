import { Globe, Mail, Store } from "lucide-react";
import { Link } from "react-router-dom";

export function StorefrontFooter() {
  return (
    <footer className="border-t border-border bg-card text-foreground">
      <div className="mx-auto max-w-7xl px-4 py-12 sm:px-6">
        <div className="grid grid-cols-1 gap-8 sm:grid-cols-2 lg:grid-cols-5">
          <div className="lg:col-span-2 space-y-3">
            <Link to="/" className="inline-flex items-center gap-2.5">
              <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-primary text-primary-foreground">
                <Store className="h-4 w-4" />
              </div>
              <span className="text-base font-bold tracking-tight">CommerceAdda</span>
            </Link>
            <p className="max-w-sm text-xs leading-relaxed text-muted-foreground">
              A modern multi-vendor marketplace connecting buyers with independent sellers, backed by live inventory reservations, idempotent checkout, and sub-order tracking.
            </p>
            <div className="flex items-center gap-4 pt-1 text-xs text-muted-foreground">
              <a
                href="mailto:support@commerceadda.dev"
                className="inline-flex items-center gap-1.5 hover:text-foreground"
              >
                <Mail className="h-3.5 w-3.5" />
                support@commerceadda.dev
              </a>
              <span className="inline-flex items-center gap-1.5">
                <Globe className="h-3.5 w-3.5" />
                India (INR)
              </span>
            </div>
          </div>

          <div className="space-y-3">
            <h3 className="text-xs font-semibold uppercase tracking-wider text-foreground">Shop</h3>
            <ul className="space-y-2 text-xs text-muted-foreground">
              <li><Link to="/products" className="hover:text-foreground">All Products</Link></li>
              <li><Link to="/products?category=electronics" className="hover:text-foreground">Electronics</Link></li>
              <li><Link to="/products?category=audio-headphones" className="hover:text-foreground">Audio &amp; Headphones</Link></li>
              <li><Link to="/products?category=home-kitchen" className="hover:text-foreground">Home &amp; Kitchen</Link></li>
              <li><Link to="/products?category=apparel-accessories" className="hover:text-foreground">Apparel &amp; Bags</Link></li>
            </ul>
          </div>

          <div className="space-y-3">
            <h3 className="text-xs font-semibold uppercase tracking-wider text-foreground">Customer &amp; Sellers</h3>
            <ul className="space-y-2 text-xs text-muted-foreground">
              <li><Link to="/cart" className="hover:text-foreground">Shopping Cart</Link></li>
              <li><Link to="/orders" className="hover:text-foreground">Order Tracking</Link></li>
              <li><Link to="/addresses" className="hover:text-foreground">Saved Addresses</Link></li>
              <li><Link to="/notifications" className="hover:text-foreground">Notification Center</Link></li>
              <li><Link to="/profile" className="hover:text-foreground">Become a Seller</Link></li>
            </ul>
          </div>

          <div className="space-y-3">
            <h3 className="text-xs font-semibold uppercase tracking-wider text-foreground">Company &amp; Policies</h3>
            <ul className="space-y-2 text-xs text-muted-foreground">
              <li><Link to="/products?sort=createdAt" className="hover:text-foreground">New Arrivals</Link></li>
              <li><Link to="/products?sort=price" className="hover:text-foreground">Best Value Finds</Link></li>
              <li><Link to="/login" className="hover:text-foreground">Account Sign In</Link></li>
              <li><span className="text-subtle">Privacy &amp; Terms (v1)</span></li>
              <li><span className="text-subtle">Seller Onboarding Policy</span></li>
            </ul>
          </div>
        </div>

        <div className="mt-10 flex flex-col items-center justify-between gap-3 border-t border-border pt-6 text-xs text-muted-foreground sm:flex-row">
          <p>© {new Date().getFullYear()} CommerceAdda. Built for multi-vendor commerce reliability.</p>
          <div className="flex items-center gap-4">
            <a href="#top" className="hover:text-foreground">Back to top</a>
          </div>
        </div>
      </div>
    </footer>
  );
}
