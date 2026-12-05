import { ArrowRight, Store } from "lucide-react";
import { Link } from "react-router-dom";
import { ProductImage } from "@/components/common/ProductImage";
import { buttonVariants } from "@/components/ui/button";
import { DEV_PREVIEW_PRODUCTS } from "@/lib/devSeedData";
import { formatMoney } from "@/lib/format";
import { HERO_IMAGE_SRC } from "@/lib/media";
import { cn } from "@/lib/utils";
import type { ProductResponse } from "@/types/api";

interface HeroShowcaseProps {
  highlightProducts?: ProductResponse[];
}

export function HeroShowcase({ highlightProducts }: HeroShowcaseProps) {
  const highlights =
    highlightProducts && highlightProducts.length >= 2
      ? highlightProducts.slice(0, 2)
      : DEV_PREVIEW_PRODUCTS.slice(0, 2);

  return (
    <section className="overflow-hidden rounded-xl border border-border bg-card shadow-sm">
      <div className="grid grid-cols-1 items-center gap-8 p-6 sm:p-10 lg:grid-cols-12 lg:gap-10">
        {/* Left: Marketplace Positioning & CTAs */}
        <div className="space-y-5 lg:col-span-6">
          <p className="inline-flex items-center gap-2 text-xs font-semibold uppercase tracking-wider text-primary">
            <span className="h-1.5 w-1.5 rounded-full bg-primary" />
            Multi-Vendor CommerceAdda Marketplace
          </p>

          <h1 className="text-3xl font-bold tracking-tight text-navy sm:text-4xl lg:text-[2.75rem] lg:leading-[1.12]">
            Discover Products. Support Independent Sellers.
          </h1>

          <p className="max-w-xl text-sm leading-relaxed text-muted-foreground sm:text-base">
            Explore a curated marketplace of quality products from independent sellers. Shop confidently with transparent pricing and a seamless checkout experience.
          </p>

          <div className="flex flex-wrap items-center gap-3 pt-1">
            <Link
              to="/products"
              className={cn(buttonVariants({ variant: "default", size: "lg" }))}
            >
              Explore Products
              <ArrowRight className="h-4 w-4" />
            </Link>
            <Link
              to="/profile"
              className={cn(buttonVariants({ variant: "outline", size: "lg" }))}
            >
              <Store className="h-4 w-4" />
              Become a Seller
            </Link>
          </div>

          <div className="flex flex-wrap items-center gap-x-6 gap-y-2 pt-2 text-xs text-muted-foreground">
            <span>Live warehouse stock counts</span>
            <span aria-hidden="true">·</span>
            <span>Seller-grouped carts</span>
            <span aria-hidden="true">·</span>
            <span>Idempotent order checkout</span>
          </div>
        </div>

        {/* Right: Curated Studio Product Composition + Floating Highlights */}
        <div className="relative lg:col-span-6">
          <div className="relative aspect-[4/3] w-full overflow-hidden rounded-lg border border-border bg-muted">
            <img
              src={HERO_IMAGE_SRC}
              alt="Curated marketplace electronics, kitchenware, and daily carry collection"
              className="h-full w-full object-cover"
              loading="eager"
            />
          </div>

          {/* Tasteful floating product cards (hidden on narrow phones to prevent overlap) */}
          <div className="mt-3 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:absolute lg:-bottom-4 lg:left-4 lg:right-4 lg:mt-0">
            {highlights.map((item) => (
              <Link
                key={item.id}
                to={`/products/${item.slug}`}
                className="flex items-center gap-3 rounded-lg border border-border bg-card/95 p-2.5 shadow-md backdrop-blur transition-transform duration-150 hover:-translate-y-0.5 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
              >
                <div className="h-12 w-12 shrink-0 overflow-hidden rounded-md border border-border bg-muted">
                  <ProductImage
                    src={item.images?.[0]?.url}
                    alt={item.title}
                    hint={`${item.title} ${item.sku}`}
                    lazy={false}
                  />
                </div>
                <div className="min-w-0 flex-1">
                  <p className="truncate text-xs font-semibold text-foreground">{item.title}</p>
                  <p className="mt-0.5 font-mono text-xs font-bold tabular-nums text-primary">
                    {formatMoney(item.price, item.currency)}
                  </p>
                </div>
              </Link>
            ))}
          </div>
        </div>
      </div>
    </section>
  );
}
