import { ArrowRight } from "lucide-react";
import { Link } from "react-router-dom";
import { buttonVariants } from "@/components/ui/button";
import { cn } from "@/lib/utils";

interface PromotionalCollectionBannerProps {
  eyebrow?: string;
  title?: string;
  description?: string;
  primaryTo?: string;
  primaryLabel?: string;
  secondaryTo?: string;
  secondaryLabel?: string;
}

export function PromotionalCollectionBanner({
  eyebrow = "Seasonal Spotlight",
  title = "Workspace & Home Essentials from Verified Independent Stores",
  description = "Browse tactile keyboards, wireless audio, and precision kitchen gear stocked directly by CommerceAdda sellers.",
  primaryTo = "/products?category=electronics",
  primaryLabel = "Shop Electronics",
  secondaryTo = "/products?category=home-kitchen",
  secondaryLabel = "Explore Home & Kitchen",
}: PromotionalCollectionBannerProps) {
  return (
    <section className="overflow-hidden rounded-xl border border-border bg-card">
      <div className="grid grid-cols-1 items-center gap-6 p-6 sm:p-8 lg:grid-cols-12">
        <div className="space-y-3 lg:col-span-8">
          <span className="inline-block rounded bg-promotion/15 px-2.5 py-1 text-xs font-semibold text-warning">
            {eyebrow}
          </span>
          <h2 className="text-xl font-bold tracking-tight text-navy sm:text-2xl">{title}</h2>
          <p className="max-w-2xl text-sm text-muted-foreground">{description}</p>
        </div>
        <div className="flex flex-wrap gap-3 lg:col-span-4 lg:justify-end">
          <Link to={primaryTo} className={cn(buttonVariants({ variant: "default" }))}>
            {primaryLabel}
            <ArrowRight className="h-4 w-4" />
          </Link>
          <Link to={secondaryTo} className={cn(buttonVariants({ variant: "outline" }))}>
            {secondaryLabel}
          </Link>
        </div>
      </div>
    </section>
  );
}
