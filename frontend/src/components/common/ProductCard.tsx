import { ShoppingCart, Star } from "lucide-react";
import { Link } from "react-router-dom";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { formatMoney, shortId } from "@/lib/format";
import { cn } from "@/lib/utils";
import type { InventoryAvailabilityResponse, ProductResponse } from "@/types/api";
import { ProductImage } from "./ProductImage";
import { StatusBadge } from "./StatusBadge";

interface ProductCardProps {
  product: ProductResponse;
  availability?: InventoryAvailabilityResponse;
  variant?: "grid" | "list";
  originalPrice?: number;
  rating?: number;
  onAddToCart?: (product: ProductResponse) => void;
  isAdding?: boolean;
}

export function ProductCard({
  product,
  availability,
  variant = "grid",
  originalPrice,
  rating,
  onAddToCart,
  isAdding,
}: ProductCardProps) {
  const primaryImage =
    product.images?.find((img) => img.primary)?.url ?? product.images?.[0]?.url ?? null;

  const availableQty = availability?.availableQty ?? null;
  const stockStatus =
    availableQty === null
      ? { code: "IN_STOCK", label: "Checking..." }
      : availableQty <= 0
      ? { code: "OUT_OF_STOCK", label: "Out of Stock" }
      : availableQty <= 5
      ? { code: "LOW_STOCK", label: `Low Stock (${availableQty})` }
      : { code: "IN_STOCK", label: "In Stock" };

  const outOfStock = availableQty !== null && availableQty <= 0;
  const discountPct =
    typeof originalPrice === "number" && originalPrice > product.price
      ? Math.round(((originalPrice - product.price) / originalPrice) * 100)
      : null;

  const isList = variant === "list";

  return (
    <Card
      className={cn(
        "group flex overflow-hidden transition-all duration-150 hover:shadow-md",
        isList ? "flex-col sm:flex-row" : "flex-col hover:-translate-y-0.5"
      )}
    >
      <Link
        to={`/products/${product.slug}`}
        className={cn(
          "relative overflow-hidden bg-muted focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary",
          isList ? "aspect-[4/3] w-full shrink-0 sm:w-56" : "aspect-[4/3] w-full"
        )}
      >
        <ProductImage
          src={primaryImage}
          alt={product.title}
          hint={`${product.title} ${product.sku}`}
          imgClassName="transition-transform duration-300 group-hover:scale-105"
        />
        {discountPct !== null && (
          <Badge className="absolute left-2.5 top-2.5 bg-promotion text-promotion-foreground font-mono">
            -{discountPct}%
          </Badge>
        )}
      </Link>

      <div className="flex flex-1 flex-col p-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <span className="truncate font-mono text-[11px] uppercase tracking-wider text-muted-foreground">
            {product.brand || `Seller ${shortId(product.sellerId)}`} · {product.sku}
          </span>
          {availability && <StatusBadge status={stockStatus.code} label={stockStatus.label} />}
        </div>

        <Link
          to={`/products/${product.slug}`}
          className={cn(
            "mt-1.5 font-semibold text-foreground transition-colors hover:text-primary",
            isList ? "text-base" : "line-clamp-2 text-sm"
          )}
        >
          {product.title}
        </Link>

        {isList && product.description && (
          <p className="mt-1.5 line-clamp-2 text-xs leading-relaxed text-muted-foreground">
            {product.description}
          </p>
        )}

        {typeof rating === "number" && (
          <div className="mt-1.5 flex items-center gap-1 text-xs text-muted-foreground">
            <Star className="h-3.5 w-3.5 fill-promotion text-promotion" />
            <span className="font-mono tabular-nums">{rating.toFixed(1)}</span>
          </div>
        )}

        <div className="mt-auto flex flex-wrap items-center justify-between gap-2 pt-4">
          <div className="flex items-baseline gap-2">
            <span className="font-mono text-base font-bold tabular-nums text-navy">
              {formatMoney(product.price, product.currency)}
            </span>
            {discountPct !== null && originalPrice && (
              <span className="font-mono text-xs tabular-nums text-muted-foreground line-through">
                {formatMoney(originalPrice, product.currency)}
              </span>
            )}
          </div>

          {onAddToCart && (
            <Button
              size="sm"
              disabled={outOfStock || isAdding}
              onClick={() => onAddToCart(product)}
              aria-label={`Add ${product.title} to cart`}
            >
              <ShoppingCart className="h-3.5 w-3.5" />
              {isAdding ? "Adding..." : outOfStock ? "Unavailable" : "Add to Cart"}
            </Button>
          )}
        </div>
      </div>
    </Card>
  );
}
