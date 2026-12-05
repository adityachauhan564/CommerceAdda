import { useQuery } from "@tanstack/react-query";
import { Info } from "lucide-react";
import { Link } from "react-router-dom";
import { EmptyState, ErrorAlert, ProductGridSkeleton } from "@/components/common/AsyncState";
import { CategoryCard } from "@/components/common/CategoryCard";
import { ProductCard } from "@/components/common/ProductCard";
import { HeroShowcase } from "@/components/storefront/HeroShowcase";
import { PromotionalCollectionBanner } from "@/components/storefront/PromotionalCollectionBanner";
import { TrustBenefitStrip } from "@/components/storefront/TrustBenefitStrip";
import { StorefrontLayout } from "@/components/layout/StorefrontLayout";
import { buttonVariants } from "@/components/ui/button";
import { useAddToCart } from "@/hooks/useAddToCart";
import { DEV_PREVIEW_AVAILABILITY, DEV_PREVIEW_CATEGORIES, DEV_PREVIEW_PRODUCTS } from "@/lib/devSeedData";
import { catalogApi, inventoryApi } from "@/services/api";

export function HomePage() {
  const { addToCart, addingProductId } = useAddToCart();

  const categoriesQuery = useQuery({
    queryKey: ["catalog", "categories"],
    queryFn: catalogApi.listCategories,
    retry: false,
  });

  const productsQuery = useQuery({
    queryKey: ["catalog", "products", "home"],
    queryFn: () => catalogApi.listProducts({ page: 0, size: 8, sort: "createdAt" }),
    retry: false,
  });

  const isDevOfflineFallback =
    import.meta.env.DEV &&
    productsQuery.isError &&
    categoriesQuery.isError;

  const categories = isDevOfflineFallback
    ? DEV_PREVIEW_CATEGORIES
    : (categoriesQuery.data ?? []);

  const products = isDevOfflineFallback
    ? DEV_PREVIEW_PRODUCTS
    : (productsQuery.data?.content ?? []);

  const productIds = products.map((p) => p.id);
  const stockQuery = useQuery({
    queryKey: ["inventory", "availability", productIds],
    queryFn: () => inventoryApi.getBatchAvailability(productIds),
    enabled: productIds.length > 0 && !isDevOfflineFallback,
    retry: false,
  });

  const stockMap = isDevOfflineFallback
    ? new Map(Object.entries(DEV_PREVIEW_AVAILABILITY))
    : new Map((stockQuery.data ?? []).map((item) => [item.productId, item]));

  return (
    <StorefrontLayout>
      <div className="space-y-10 pb-6">
        {isDevOfflineFallback && (
          <div className="flex items-center gap-2 rounded-lg border border-warning/40 bg-warning/10 px-4 py-2.5 text-xs text-foreground">
            <Info className="h-4 w-4 text-warning shrink-0" />
            <span>
              <strong>Development Preview Mode:</strong> Backend API Gateway is offline — rendering seeded catalog preview items only. Start backend services to browse live PostgreSQL data.
            </span>
          </div>
        )}

        <HeroShowcase highlightProducts={products} />

        <TrustBenefitStrip />

        {/* Shop by Category */}
        <section className="space-y-4">
          <div className="flex items-center justify-between">
            <div>
              <h2 className="text-xl font-bold tracking-tight text-navy">Shop by Category</h2>
              <p className="text-xs text-muted-foreground">Browse curated departments stocked by independent sellers</p>
            </div>
            <Link to="/products" className="text-xs font-semibold text-primary hover:underline">
              All Categories →
            </Link>
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {categories.slice(0, 4).map((cat) => (
              <CategoryCard key={cat.id} category={cat} />
            ))}
          </div>
        </section>

        {/* Featured Products */}
        <section className="space-y-4">
          <div className="flex items-center justify-between">
            <div>
              <h2 className="text-xl font-bold tracking-tight text-navy">Featured Products</h2>
              <p className="text-xs text-muted-foreground">Live catalog prices and warehouse stock availability</p>
            </div>
            <Link to="/products" className={buttonVariants({ variant: "outline", size: "sm" })}>
              Explore All
            </Link>
          </div>

          {productsQuery.isLoading ? (
            <ProductGridSkeleton count={4} />
          ) : productsQuery.isError && !isDevOfflineFallback ? (
            <ErrorAlert error={productsQuery.error} onRetry={() => productsQuery.refetch()} />
          ) : products.length === 0 ? (
            <EmptyState
              title="Catalog is currently empty"
              description="No active products were found. Check back once sellers publish listings."
            />
          ) : (
            <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-4">
              {products.map((product) => (
                <ProductCard
                  key={product.id}
                  product={product}
                  availability={stockMap.get(product.id)}
                  onAddToCart={(p) => addToCart(p, 1)}
                  isAdding={addingProductId === product.id}
                />
              ))}
            </div>
          )}
        </section>

        <PromotionalCollectionBanner />
      </div>
    </StorefrontLayout>
  );
}
