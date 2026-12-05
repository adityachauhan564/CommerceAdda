import { useQuery } from "@tanstack/react-query";
import { Filter, Info, LayoutGrid, List, SlidersHorizontal, X } from "lucide-react";
import { useEffect, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { EmptyState, ErrorAlert, ProductGridSkeleton } from "@/components/common/AsyncState";
import { Breadcrumbs } from "@/components/common/Breadcrumbs";
import { PageHeader } from "@/components/common/PageHeader";
import { PaginationBar } from "@/components/common/PaginationBar";
import { ProductCard } from "@/components/common/ProductCard";
import { StorefrontLayout } from "@/components/layout/StorefrontLayout";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label, Select } from "@/components/ui/label";
import { Sheet } from "@/components/ui/sheet";
import { useAddToCart } from "@/hooks/useAddToCart";
import { DEV_PREVIEW_AVAILABILITY, DEV_PREVIEW_CATEGORIES, DEV_PREVIEW_PRODUCTS } from "@/lib/devSeedData";
import { pageNumberOf, shortId } from "@/lib/format";
import { catalogApi, inventoryApi } from "@/services/api";

export function ProductListingPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const { addToCart, addingProductId } = useAddToCart();

  const qParam = searchParams.get("q") ?? "";
  const categoryParam = searchParams.get("category") ?? "";
  const sellerIdParam = searchParams.get("sellerId") ?? "";
  const brandParam = searchParams.get("brand") ?? "";
  const minPriceParam = searchParams.get("minPrice") ?? "";
  const maxPriceParam = searchParams.get("maxPrice") ?? "";
  const inStockParam = searchParams.get("inStock") === "true";
  const sortParam = searchParams.get("sort") ?? "createdAt,desc";
  const pageParam = Number(searchParams.get("page") ?? "0") || 0;

  const [viewMode, setViewMode] = useState<"grid" | "list">("grid");
  const [mobileFiltersOpen, setMobileFiltersOpen] = useState(false);
  const [searchDraft, setSearchDraft] = useState(qParam);
  const [brandDraft, setBrandDraft] = useState(brandParam);

  useEffect(() => {
    setSearchDraft(qParam);
  }, [qParam]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      if (searchDraft !== qParam) {
        updateParam("q", searchDraft);
      }
    }, 300);
    return () => window.clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [searchDraft]);

  const updateParam = (key: string, value: string, resetPage = true) => {
    const next = new URLSearchParams(searchParams);
    if (value.trim()) {
      next.set(key, value.trim());
    } else {
      next.delete(key);
    }
    if (resetPage && key !== "page") {
      next.set("page", "0");
    }
    setSearchParams(next, { replace: true });
  };

  const clearAll = () => {
    setSearchDraft("");
    setBrandDraft("");
    setSearchParams({});
  };

  const categoriesQuery = useQuery({
    queryKey: ["catalog", "categories"],
    queryFn: catalogApi.listCategories,
    retry: false,
  });

  const productsQuery = useQuery({
    queryKey: [
      "catalog",
      "products",
      qParam,
      categoryParam,
      sellerIdParam,
      brandParam,
      minPriceParam,
      maxPriceParam,
      sortParam,
      pageParam,
    ],
    queryFn: () =>
      catalogApi.listProducts({
        q: qParam || undefined,
        category: categoryParam || undefined,
        sellerId: sellerIdParam || undefined,
        brand: brandParam || undefined,
        minPrice: minPriceParam ? Number(minPriceParam) : undefined,
        maxPrice: maxPriceParam ? Number(maxPriceParam) : undefined,
        sort: sortParam,
        page: pageParam,
        size: 12,
      }),
    retry: false,
  });

  const isDevOfflineFallback = import.meta.env.DEV && productsQuery.isError;
  const categories = isDevOfflineFallback && categoriesQuery.isError ? DEV_PREVIEW_CATEGORIES : (categoriesQuery.data ?? []);

  const baseProducts = isDevOfflineFallback
    ? DEV_PREVIEW_PRODUCTS.filter((p) => {
        if (qParam && !`${p.title} ${p.sku} ${p.brand ?? ""}`.toLowerCase().includes(qParam.toLowerCase())) {
          return false;
        }
        if (categoryParam && !p.categories.some((c) => c.slug === categoryParam)) {
          return false;
        }
        if (sellerIdParam && p.sellerId !== sellerIdParam) {
          return false;
        }
        if (brandParam && !(p.brand ?? "").toLowerCase().includes(brandParam.toLowerCase())) {
          return false;
        }
        if (minPriceParam && p.price < Number(minPriceParam)) {
          return false;
        }
        if (maxPriceParam && p.price > Number(maxPriceParam)) {
          return false;
        }
        return true;
      }).sort((a, b) => {
        if (sortParam === "price,asc") {
          return a.price - b.price;
        }
        if (sortParam === "price,desc") {
          return b.price - a.price;
        }
        if (sortParam === "title,asc") {
          return a.title.localeCompare(b.title);
        }
        return 0;
      })
    : (productsQuery.data?.content ?? []);

  const productIds = baseProducts.map((p) => p.id);
  const stockQuery = useQuery({
    queryKey: ["inventory", "availability", productIds],
    queryFn: () => inventoryApi.getBatchAvailability(productIds),
    enabled: productIds.length > 0 && !isDevOfflineFallback,
    retry: false,
  });

  const stockMap = isDevOfflineFallback
    ? new Map(Object.entries(DEV_PREVIEW_AVAILABILITY))
    : new Map((stockQuery.data ?? []).map((item) => [item.productId, item]));

  const visibleProducts = inStockParam
    ? baseProducts.filter((p) => {
        const stock = stockMap.get(p.id);
        return stock ? stock.availableQty > 0 : true;
      })
    : baseProducts;

  const hasFilters = Boolean(
    qParam || categoryParam || sellerIdParam || brandParam || minPriceParam || maxPriceParam || inStockParam
  );

  const renderFilterControls = (idPrefix: string) => (
    <div className="space-y-5">
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-2 text-sm font-semibold">
          <Filter className="h-4 w-4 text-primary" />
          Refine Catalog
        </div>
        {hasFilters && (
          <button type="button" onClick={clearAll} className="text-xs font-medium text-primary hover:underline">
            Clear all
          </button>
        )}
      </div>

      <div className="space-y-1.5">
        <Label htmlFor={`${idPrefix}-q`}>Keyword or SKU</Label>
        <Input
          id={`${idPrefix}-q`}
          value={searchDraft}
          onChange={(e) => setSearchDraft(e.target.value)}
          placeholder="Search products..."
        />
      </div>

      <div className="space-y-1.5">
        <Label htmlFor={`${idPrefix}-cat`}>Category</Label>
        <Select
          id={`${idPrefix}-cat`}
          value={categoryParam}
          onChange={(e) => updateParam("category", e.target.value)}
        >
          <option value="">All Categories</option>
          {categories.map((c) => (
            <option key={c.id} value={c.slug}>
              {c.name}
            </option>
          ))}
        </Select>
      </div>

      <div className="space-y-1.5">
        <Label htmlFor={`${idPrefix}-brand`}>Brand</Label>
        <div className="flex gap-1.5">
          <Input
            id={`${idPrefix}-brand`}
            value={brandDraft}
            onChange={(e) => setBrandDraft(e.target.value)}
            placeholder="e.g. SoundCraft"
          />
          <Button variant="outline" size="sm" onClick={() => updateParam("brand", brandDraft)}>
            Apply
          </Button>
        </div>
      </div>

      <div className="grid grid-cols-2 gap-2">
        <div className="space-y-1.5">
          <Label htmlFor={`${idPrefix}-min`}>Min INR</Label>
          <Input
            id={`${idPrefix}-min`}
            type="number"
            min={0}
            value={minPriceParam}
            onChange={(e) => updateParam("minPrice", e.target.value)}
          />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor={`${idPrefix}-max`}>Max INR</Label>
          <Input
            id={`${idPrefix}-max`}
            type="number"
            min={0}
            value={maxPriceParam}
            onChange={(e) => updateParam("maxPrice", e.target.value)}
          />
        </div>
      </div>

      <label className="flex cursor-pointer items-center justify-between rounded-md border border-border px-3 py-2 text-xs font-medium">
        <span>In Stock Only</span>
        <input
          type="checkbox"
          checked={inStockParam}
          onChange={(e) => updateParam("inStock", e.target.checked ? "true" : "")}
        />
      </label>
    </div>
  );

  return (
    <StorefrontLayout>
      <div className="space-y-5">
        <Breadcrumbs
          items={[
            { label: "Home", to: "/" },
            { label: "Products", to: categoryParam ? "/products" : undefined },
            ...(categoryParam ? [{ label: categoryParam }] : []),
          ]}
        />

        <PageHeader
          title="Product Catalog"
          description="Discover quality goods across independent CommerceAdda sellers with live warehouse stock."
          actions={
            <div className="flex flex-wrap items-center gap-2">
              <Button
                variant="outline"
                size="sm"
                className="lg:hidden"
                onClick={() => setMobileFiltersOpen(true)}
              >
                <SlidersHorizontal className="h-3.5 w-3.5" />
                Filters
              </Button>

              <Select
                aria-label="Sort products"
                value={sortParam}
                onChange={(e) => updateParam("sort", e.target.value, false)}
                className="w-44"
              >
                <option value="createdAt,desc">Newest Arrivals</option>
                <option value="price,asc">Price: Low to High</option>
                <option value="price,desc">Price: High to Low</option>
                <option value="title,asc">Title: A to Z</option>
              </Select>

              <div className="flex rounded-md border border-border bg-card p-0.5">
                <button
                  type="button"
                  aria-label="Grid view"
                  aria-pressed={viewMode === "grid"}
                  onClick={() => setViewMode("grid")}
                  className={`rounded p-1.5 ${viewMode === "grid" ? "bg-primary text-primary-foreground" : "text-muted-foreground hover:text-foreground"}`}
                >
                  <LayoutGrid className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  aria-label="List view"
                  aria-pressed={viewMode === "list"}
                  onClick={() => setViewMode("list")}
                  className={`rounded p-1.5 ${viewMode === "list" ? "bg-primary text-primary-foreground" : "text-muted-foreground hover:text-foreground"}`}
                >
                  <List className="h-4 w-4" />
                </button>
              </div>
            </div>
          }
        />

        {isDevOfflineFallback && (
          <div className="flex items-center gap-2 rounded-lg border border-warning/40 bg-warning/10 px-4 py-2 text-xs">
            <Info className="h-4 w-4 text-warning shrink-0" />
            <span>Development Preview Mode: filtering offline seed catalog data.</span>
          </div>
        )}

        <div className="flex flex-col gap-6 lg:flex-row">
          <aside className="hidden w-64 shrink-0 self-start rounded-lg border border-border bg-card p-5 lg:block">
            {renderFilterControls("desktop")}
          </aside>

          <div className="flex-1 space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-muted-foreground">
              <span className="tabular-nums">
                Showing {visibleProducts.length}
                {productsQuery.data ? ` of ${productsQuery.data.totalElements}` : ""} items
              </span>
            </div>

            {hasFilters && (
              <div className="flex flex-wrap items-center gap-2">
                {qParam && (
                  <Badge variant="secondary" className="gap-1">
                    Search: {qParam}
                    <button type="button" onClick={() => { setSearchDraft(""); updateParam("q", ""); }} aria-label="Remove search filter">
                      <X className="h-3 w-3" />
                    </button>
                  </Badge>
                )}
                {categoryParam && (
                  <Badge variant="secondary" className="gap-1">
                    Category: {categoryParam}
                    <button type="button" onClick={() => updateParam("category", "")} aria-label="Remove category filter">
                      <X className="h-3 w-3" />
                    </button>
                  </Badge>
                )}
                {sellerIdParam && (
                  <Badge variant="secondary" className="gap-1 font-mono">
                    Seller: {shortId(sellerIdParam)}
                    <button type="button" onClick={() => updateParam("sellerId", "")} aria-label="Remove seller filter">
                      <X className="h-3 w-3" />
                    </button>
                  </Badge>
                )}
                {brandParam && (
                  <Badge variant="secondary" className="gap-1">
                    Brand: {brandParam}
                    <button type="button" onClick={() => { setBrandDraft(""); updateParam("brand", ""); }} aria-label="Remove brand filter">
                      <X className="h-3 w-3" />
                    </button>
                  </Badge>
                )}
                {(minPriceParam || maxPriceParam) && (
                  <Badge variant="secondary" className="gap-1 font-mono">
                    Price: {minPriceParam || "0"}–{maxPriceParam || "∞"}
                    <button
                      type="button"
                      onClick={() => {
                        const next = new URLSearchParams(searchParams);
                        next.delete("minPrice");
                        next.delete("maxPrice");
                        setSearchParams(next, { replace: true });
                      }}
                      aria-label="Remove price filter"
                    >
                      <X className="h-3 w-3" />
                    </button>
                  </Badge>
                )}
                {inStockParam && (
                  <Badge variant="secondary" className="gap-1">
                    In Stock Only
                    <button type="button" onClick={() => updateParam("inStock", "")} aria-label="Remove availability filter">
                      <X className="h-3 w-3" />
                    </button>
                  </Badge>
                )}
              </div>
            )}

            {productsQuery.isLoading ? (
              <ProductGridSkeleton count={6} />
            ) : productsQuery.isError && !isDevOfflineFallback ? (
              <ErrorAlert error={productsQuery.error} onRetry={() => productsQuery.refetch()} />
            ) : visibleProducts.length === 0 ? (
              <EmptyState
                title="No matching products"
                description="Try removing a filter or broadening your price/search criteria."
                action={<Button onClick={clearAll}>Clear Filters</Button>}
              />
            ) : (
              <>
                <div
                  className={
                    viewMode === "list"
                      ? "flex flex-col gap-4"
                      : "grid grid-cols-1 gap-5 sm:grid-cols-2 xl:grid-cols-3"
                  }
                >
                  {visibleProducts.map((product) => (
                    <ProductCard
                      key={product.id}
                      product={product}
                      availability={stockMap.get(product.id)}
                      variant={viewMode}
                      onAddToCart={(p) => addToCart(p, 1)}
                      isAdding={addingProductId === product.id}
                    />
                  ))}
                </div>
                {productsQuery.data && (
                  <PaginationBar
                    page={pageNumberOf(productsQuery.data)}
                    totalPages={productsQuery.data.totalPages}
                    totalElements={productsQuery.data.totalElements}
                    onPageChange={(next) => updateParam("page", String(next), false)}
                  />
                )}
              </>
            )}
          </div>
        </div>
      </div>

      <Sheet
        open={mobileFiltersOpen}
        onClose={() => setMobileFiltersOpen(false)}
        title="Filter Products"
        side="left"
      >
        {renderFilterControls("mobile")}
        <div className="mt-6">
          <Button className="w-full" onClick={() => setMobileFiltersOpen(false)}>
            View {visibleProducts.length} Results
          </Button>
        </div>
      </Sheet>
    </StorefrontLayout>
  );
}
