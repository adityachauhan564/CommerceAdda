import { useQuery } from "@tanstack/react-query";
import { ArrowRight, CheckCircle2, Info, Minus, Plus, ShieldCheck, ShoppingCart, Store, Truck } from "lucide-react";
import { useState } from "react";
import { Link } from "react-router-dom";
import { useParams } from "react-router-dom";
import { ErrorAlert } from "@/components/common/AsyncState";
import { Breadcrumbs } from "@/components/common/Breadcrumbs";
import { ProductImage } from "@/components/common/ProductImage";
import { StatusBadge } from "@/components/common/StatusBadge";
import { CollectionPlaceholder } from "@/components/storefront/CollectionPlaceholder";
import { StorefrontLayout } from "@/components/layout/StorefrontLayout";
import { Badge, Skeleton } from "@/components/ui/badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { Card, CardContent } from "@/components/ui/card";
import { useAuth } from "@/contexts/AuthContext";
import { useAddToCart } from "@/hooks/useAddToCart";
import { DEV_PREVIEW_AVAILABILITY, DEV_PREVIEW_PRODUCTS } from "@/lib/devSeedData";
import { formatMoney, shortId } from "@/lib/format";
import { catalogApi, inventoryApi } from "@/services/api";

export function ProductDetailPage() {
  const { slug = "" } = useParams();
  const { isAuthenticated } = useAuth();
  const { addToCart, addingProductId } = useAddToCart();
  const [selectedImageIdx, setSelectedImageIdx] = useState(0);
  const [qty, setQty] = useState(1);
  const [recentlyAddedQty, setRecentlyAddedQty] = useState<number | null>(null);

  const productQuery = useQuery({
    queryKey: ["catalog", "product", slug],
    queryFn: () => catalogApi.getProductBySlug(slug),
    enabled: Boolean(slug),
    retry: false,
  });

  const devFallbackProduct =
    import.meta.env.DEV && productQuery.isError
      ? DEV_PREVIEW_PRODUCTS.find((p) => p.slug === slug) ?? null
      : null;

  const product = devFallbackProduct ?? productQuery.data;

  const stockQuery = useQuery({
    queryKey: ["inventory", "product", product?.id],
    queryFn: () => inventoryApi.getProductStock(product!.id),
    enabled: Boolean(product?.id) && !devFallbackProduct,
    retry: false,
  });

  const primaryCatSlug = product?.categories?.[0]?.slug;
  const relatedQuery = useQuery({
    queryKey: ["catalog", "related", primaryCatSlug],
    queryFn: () => catalogApi.listProducts({ category: primaryCatSlug, page: 0, size: 5 }),
    enabled: Boolean(primaryCatSlug) && !devFallbackProduct,
    retry: false,
  });

  const relatedProducts = devFallbackProduct
    ? DEV_PREVIEW_PRODUCTS.filter((p) => p.id !== devFallbackProduct.id).slice(0, 4)
    : (relatedQuery.data?.content ?? []).filter((p) => p.id !== product?.id).slice(0, 4);

  const stock = devFallbackProduct ? DEV_PREVIEW_AVAILABILITY[devFallbackProduct.id] : stockQuery.data;
  const images = product?.images ?? [];
  const activeImage = images[selectedImageIdx]?.url ?? images[0]?.url ?? null;
  const availableQty = stock?.availableQty ?? null;
  const outOfStock = availableQty !== null && availableQty <= 0;
  const maxSelectable = availableQty !== null ? Math.min(99, Math.max(1, availableQty)) : 99;

  const handleAdd = () => {
    if (!product) {
      return;
    }
    addToCart(product, qty);
    if (isAuthenticated) {
      setRecentlyAddedQty(qty);
    }
  };

  return (
    <StorefrontLayout>
      <div className="space-y-8 pb-6">
        <Breadcrumbs
          items={[
            { label: "Home", to: "/" },
            { label: "Products", to: "/products" },
            ...(product?.categories?.[0]
              ? [
                  {
                    label: product.categories[0].name,
                    to: `/products?category=${encodeURIComponent(product.categories[0].slug)}`,
                  },
                ]
              : []),
            { label: product?.title ?? "Product Detail" },
          ]}
        />

        {devFallbackProduct && (
          <div className="flex items-center gap-2 rounded-lg border border-warning/40 bg-warning/10 px-4 py-2 text-xs">
            <Info className="h-4 w-4 text-warning shrink-0" />
            <span>Development Preview Mode: displaying offline catalog seed record.</span>
          </div>
        )}

        {productQuery.isLoading ? (
          <div className="grid grid-cols-1 gap-8 lg:grid-cols-2">
            <Skeleton className="aspect-[4/3] w-full" />
            <div className="space-y-4">
              <Skeleton className="h-8 w-3/4" />
              <Skeleton className="h-6 w-1/3" />
              <Skeleton className="h-24 w-full" />
            </div>
          </div>
        ) : productQuery.isError && !devFallbackProduct ? (
          <ErrorAlert error={productQuery.error} onRetry={() => productQuery.refetch()} />
        ) : product ? (
          <>
            <div className="grid grid-cols-1 gap-8 lg:grid-cols-12">
              {/* Image Gallery */}
              <div className="space-y-3 lg:col-span-6">
                <div className="aspect-[4/3] overflow-hidden rounded-xl border border-border bg-muted">
                  <ProductImage
                    src={activeImage}
                    alt={product.title}
                    hint={`${product.title} ${product.sku}`}
                    lazy={false}
                  />
                </div>
                {images.length > 1 && (
                  <div className="flex gap-2.5 overflow-x-auto pb-1">
                    {images.map((img, idx) => (
                      <button
                        key={img.id}
                        type="button"
                        onClick={() => setSelectedImageIdx(idx)}
                        className={`h-16 w-20 shrink-0 overflow-hidden rounded-md border transition-all ${
                          idx === selectedImageIdx ? "border-primary ring-2 ring-primary/30" : "border-border opacity-80 hover:opacity-100"
                        }`}
                      >
                        <ProductImage src={img.url} alt={img.altText || product.title} hint={product.sku} lazy={false} />
                      </button>
                    ))}
                  </div>
                )}
              </div>

              {/* Product Buy Box */}
              <div className="space-y-5 lg:col-span-6">
                <div className="flex flex-wrap items-center gap-2">
                  {(product.categories ?? []).map((cat) => (
                    <Badge key={cat.id} variant="secondary">
                      {cat.name}
                    </Badge>
                  ))}
                  <span className="font-mono text-xs text-muted-foreground">SKU: {product.sku}</span>
                </div>

                <h1 className="text-2xl font-bold tracking-tight text-navy sm:text-3xl">{product.title}</h1>

                <div className="flex flex-wrap items-center gap-4">
                  <span className="font-mono text-3xl font-bold tabular-nums text-navy">
                    {formatMoney(product.price, product.currency)}
                  </span>
                  {stock && (
                    <StatusBadge
                      status={outOfStock ? "OUT_OF_STOCK" : availableQty !== null && availableQty <= 5 ? "LOW_STOCK" : "IN_STOCK"}
                      label={
                        outOfStock
                          ? "Out of Stock"
                          : availableQty !== null && availableQty <= 5
                          ? `Low Stock · ${availableQty} left`
                          : `In Stock (${availableQty})`
                      }
                    />
                  )}
                </div>

                <div className="flex flex-wrap items-center gap-3 text-xs text-muted-foreground">
                  <span>Brand: <strong className="text-foreground">{product.brand || "Independent"}</strong></span>
                  <span aria-hidden="true">·</span>
                  <Link
                    to={`/products?sellerId=${encodeURIComponent(product.sellerId)}`}
                    className="inline-flex items-center gap-1 font-mono text-primary hover:underline"
                  >
                    <Store className="h-3.5 w-3.5" />
                    Seller {shortId(product.sellerId)}
                  </Link>
                </div>

                <p className="whitespace-pre-line text-sm leading-relaxed text-muted-foreground">
                  {product.description}
                </p>

                {/* Quantity & CTA */}
                <div className="space-y-3 border-y border-border py-5">
                  <div className="flex flex-wrap items-center gap-4">
                    <div className="flex items-center rounded-md border border-border bg-card">
                      <button
                        type="button"
                        aria-label="Decrease quantity"
                        disabled={qty <= 1}
                        onClick={() => setQty((q) => Math.max(1, q - 1))}
                        className="p-2.5 text-muted-foreground hover:text-foreground disabled:opacity-40"
                      >
                        <Minus className="h-4 w-4" />
                      </button>
                      <span className="w-10 text-center font-mono text-sm font-medium tabular-nums">{qty}</span>
                      <button
                        type="button"
                        aria-label="Increase quantity"
                        disabled={qty >= maxSelectable || outOfStock}
                        onClick={() => setQty((q) => Math.min(maxSelectable, q + 1))}
                        className="p-2.5 text-muted-foreground hover:text-foreground disabled:opacity-40"
                      >
                        <Plus className="h-4 w-4" />
                      </button>
                    </div>

                    <Button
                      size="lg"
                      disabled={outOfStock || addingProductId === product.id}
                      onClick={handleAdd}
                    >
                      <ShoppingCart className="h-4 w-4" />
                      {addingProductId === product.id
                        ? "Adding to Cart..."
                        : outOfStock
                        ? "Currently Unavailable"
                        : "Add to Cart"}
                    </Button>
                  </div>

                  {recentlyAddedQty !== null && (
                    <div className="flex flex-wrap items-center justify-between gap-2 rounded-md border border-success/40 bg-success/10 px-3.5 py-2.5 text-xs">
                      <span className="inline-flex items-center gap-1.5 font-medium text-success">
                        <CheckCircle2 className="h-4 w-4" />
                        Added {recentlyAddedQty} item{recentlyAddedQty > 1 ? "s" : ""} to cart
                      </span>
                      <Link to="/cart" className={buttonVariants({ variant: "outline", size: "sm" })}>
                        View Cart <ArrowRight className="h-3.5 w-3.5" />
                      </Link>
                    </div>
                  )}
                </div>

                {/* Fulfillment & Specifications */}
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                  <div className="flex items-start gap-2.5 rounded-lg border border-border bg-card p-3.5 text-xs">
                    <Truck className="mt-0.5 h-4 w-4 text-primary shrink-0" />
                    <div>
                      <p className="font-semibold">Independent Seller Dispatch</p>
                      <p className="mt-0.5 text-muted-foreground">Fulfilled directly by the seller with tracking updates.</p>
                    </div>
                  </div>
                  <div className="flex items-start gap-2.5 rounded-lg border border-border bg-card p-3.5 text-xs">
                    <ShieldCheck className="mt-0.5 h-4 w-4 text-success shrink-0" />
                    <div>
                      <p className="font-semibold">Reserved Stock Protection</p>
                      <p className="mt-0.5 text-muted-foreground">Stock validated atomically before payment confirmation.</p>
                    </div>
                  </div>
                </div>

                {product.attributes?.length > 0 && (
                  <Card>
                    <CardContent className="p-4">
                      <h2 className="mb-3 text-sm font-semibold">Specifications</h2>
                      <dl className="divide-y divide-border text-sm">
                        {product.attributes.map((attr) => (
                          <div key={attr.id} className="grid grid-cols-3 gap-2 py-2">
                            <dt className="text-muted-foreground">{attr.key}</dt>
                            <dd className="col-span-2 font-medium">{attr.value}</dd>
                          </div>
                        ))}
                      </dl>
                    </CardContent>
                  </Card>
                )}
              </div>
            </div>

            <CollectionPlaceholder
              title="More in this Category"
              subtitle="Other active listings available in this department"
              products={relatedProducts}
              onAddToCart={(p) => addToCart(p, 1)}
              addingProductId={addingProductId}
            />
          </>
        ) : null}
      </div>
    </StorefrontLayout>
  );
}
