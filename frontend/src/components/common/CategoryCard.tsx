import { ArrowRight, Briefcase, Coffee, Cpu, Headphones, Tag, type LucideIcon } from "lucide-react";
import { Link } from "react-router-dom";
import type { CategoryResponse } from "@/types/api";

interface CategoryVisual {
  imageSrc: string;
  Icon: LucideIcon;
}

const CATEGORY_VISUALS: { match: RegExp; visual: CategoryVisual }[] = [
  { match: /audio|headphone|earbud/i, visual: { imageSrc: "/images/prod-headphones.jpg", Icon: Headphones } },
  { match: /elect|tech|gadget|key/i, visual: { imageSrc: "/images/prod-keyboard.jpg", Icon: Cpu } },
  { match: /home|kitchen|coffee/i, visual: { imageSrc: "/images/prod-kettle.jpg", Icon: Coffee } },
  { match: /apparel|bag|fashion|pack/i, visual: { imageSrc: "/images/prod-backpack.jpg", Icon: Briefcase } },
];

function resolveCategoryVisual(slug: string, name: string): CategoryVisual {
  const haystack = `${slug} ${name}`;
  for (const entry of CATEGORY_VISUALS) {
    if (entry.match.test(haystack)) {
      return entry.visual;
    }
  }
  return { imageSrc: "/images/hero-showcase.jpg", Icon: Tag };
}

interface CategoryCardProps {
  category: CategoryResponse;
  productCount?: number;
}

export function CategoryCard({ category, productCount }: CategoryCardProps) {
  const { imageSrc, Icon } = resolveCategoryVisual(category.slug, category.name);

  return (
    <Link
      to={`/products?category=${encodeURIComponent(category.slug)}`}
      className="group flex flex-col overflow-hidden rounded-lg border border-border bg-card transition-all duration-150 hover:-translate-y-0.5 hover:border-primary/50 hover:shadow-md focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
    >
      <div className="relative aspect-[16/9] w-full overflow-hidden bg-muted">
        <img
          src={imageSrc}
          alt={category.name}
          loading="lazy"
          className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
        />
        <span className="absolute left-3 top-3 inline-flex h-8 w-8 items-center justify-center rounded-md border border-border/80 bg-card/90 text-primary shadow-sm backdrop-blur">
          <Icon className="h-4 w-4" />
        </span>
      </div>

      <div className="flex flex-1 flex-col p-4">
        <div className="flex items-center justify-between gap-2">
          <h3 className="text-sm font-semibold text-foreground transition-colors group-hover:text-primary">
            {category.name}
          </h3>
          {typeof productCount === "number" && (
            <span className="font-mono text-[11px] tabular-nums text-muted-foreground">
              {productCount} items
            </span>
          )}
        </div>
        <p className="mt-1 line-clamp-2 text-xs text-muted-foreground">
          {category.description || "Explore independent seller listings"}
        </p>
        <span className="mt-auto inline-flex items-center gap-1 pt-3 text-xs font-medium text-primary">
          Explore <ArrowRight className="h-3.5 w-3.5 transition-transform group-hover:translate-x-0.5" />
        </span>
      </div>
    </Link>
  );
}
