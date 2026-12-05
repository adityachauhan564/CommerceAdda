import type { InventoryAvailabilityResponse, ProductResponse } from "@/types/api";
import { ProductCard } from "@/components/common/ProductCard";

interface CollectionPlaceholderProps {
  title: string;
  subtitle?: string;
  products: ProductResponse[];
  stockMap?: Map<string, InventoryAvailabilityResponse>;
  onAddToCart?: (product: ProductResponse) => void;
  addingProductId?: string | null;
}

/**
 * Reusable collection strip for future backend-driven Recently Viewed / Recommended feeds.
 * Returns null cleanly when no live products exist so no fabricated items are shown.
 */
export function CollectionPlaceholder({
  title,
  subtitle,
  products,
  stockMap,
  onAddToCart,
  addingProductId,
}: CollectionPlaceholderProps) {
  if (!products || products.length === 0) {
    return null;
  }

  return (
    <section className="space-y-4">
      <div>
        <h2 className="text-xl font-bold tracking-tight text-navy">{title}</h2>
        {subtitle && <p className="text-xs text-muted-foreground">{subtitle}</p>}
      </div>
      <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-4">
        {products.map((product) => (
          <ProductCard
            key={product.id}
            product={product}
            availability={stockMap?.get(product.id)}
            onAddToCart={onAddToCart}
            isAdding={addingProductId === product.id}
          />
        ))}
      </div>
    </section>
  );
}
