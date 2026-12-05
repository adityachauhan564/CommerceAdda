import { useQuery } from "@tanstack/react-query";
import {
  LogOut,
  MapPin,
  Menu,
  Moon,
  Package,
  Search,
  ShieldCheck,
  ShoppingCart,
  Store,
  Sun,
  User,
} from "lucide-react";
import { useEffect, useRef, useState, type FormEvent, type ReactNode } from "react";
import { Link, useNavigate } from "react-router-dom";
import { NotificationBell } from "@/components/common/NotificationBell";
import { ProductImage } from "@/components/common/ProductImage";
import { Button, buttonVariants } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Sheet } from "@/components/ui/sheet";
import { useAuth } from "@/contexts/AuthContext";
import { useTheme } from "@/contexts/ThemeContext";
import { formatMoney } from "@/lib/format";
import { cn } from "@/lib/utils";
import { cartApi, catalogApi } from "@/services/api";
import { AnnouncementBar } from "./AnnouncementBar";
import { StorefrontFooter } from "./StorefrontFooter";

export function StorefrontLayout({ children }: { children: ReactNode }) {
  const navigate = useNavigate();
  const { user, isAuthenticated, logout, hasRole, hasAnyRole } = useAuth();
  const { theme, toggleTheme } = useTheme();
  const [searchTerm, setSearchTerm] = useState("");
  const [debouncedQuery, setDebouncedQuery] = useState("");
  const [suggestionsOpen, setSuggestionsOpen] = useState(false);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const searchBoxRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const timer = window.setTimeout(() => setDebouncedQuery(searchTerm.trim()), 250);
    return () => window.clearTimeout(timer);
  }, [searchTerm]);

  useEffect(() => {
    const onPointerDown = (event: MouseEvent) => {
      if (searchBoxRef.current && !searchBoxRef.current.contains(event.target as Node)) {
        setSuggestionsOpen(false);
      }
    };
    document.addEventListener("mousedown", onPointerDown);
    return () => document.removeEventListener("mousedown", onPointerDown);
  }, []);

  const { data: categories } = useQuery({
    queryKey: ["catalog", "categories"],
    queryFn: catalogApi.listCategories,
    staleTime: 60_000,
    retry: false,
  });

  const { data: cart } = useQuery({
    queryKey: ["cart"],
    queryFn: cartApi.getCart,
    enabled: isAuthenticated && hasRole("CUSTOMER"),
  });

  const suggestionsQuery = useQuery({
    queryKey: ["catalog", "suggestions", debouncedQuery],
    queryFn: () => catalogApi.listProducts({ q: debouncedQuery, page: 0, size: 5 }),
    enabled: suggestionsOpen && debouncedQuery.length >= 2,
    retry: false,
  });

  const handleSearch = (e: FormEvent) => {
    e.preventDefault();
    setSuggestionsOpen(false);
    const trimmed = searchTerm.trim();
    navigate(trimmed ? `/products?q=${encodeURIComponent(trimmed)}` : "/products");
  };

  return (
    <div id="top" className="flex min-h-screen flex-col bg-background text-foreground">
      <a
        href="#main-content"
        className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-50 focus:rounded-md focus:bg-primary focus:px-3 focus:py-2 focus:text-sm focus:font-semibold focus:text-primary-foreground focus:shadow-md"
      >
        Skip to main content
      </a>
      <AnnouncementBar />

      <header className="sticky top-0 z-40 border-b border-border bg-card/95 backdrop-blur">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-3 px-4 py-2.5 sm:px-6">
          {/* Left: Mobile Drawer Trigger + Brand */}
          <div className="flex items-center gap-2.5">
            <Button
              variant="outline"
              size="icon"
              className="lg:hidden"
              onClick={() => setMobileMenuOpen(true)}
              aria-label="Open navigation menu"
            >
              <Menu className="h-4 w-4" />
            </Button>

            <Link
              to="/"
              className="flex items-center gap-2.5 rounded-md focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
            >
              <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-primary text-primary-foreground shadow-sm">
                <Store className="h-5 w-5" />
              </div>
              <div className="leading-tight">
                <span className="text-base font-bold tracking-tight text-navy sm:text-lg">
                  CommerceAdda
                </span>
                <span className="hidden text-[11px] font-medium text-muted-foreground sm:block">
                  Multi-Vendor Marketplace
                </span>
              </div>
            </Link>
          </div>

          {/* Center: Prominent Search + Live Suggestions */}
          <div ref={searchBoxRef} className="relative order-3 w-full basis-full lg:order-2 lg:mx-4 lg:basis-auto lg:flex-1 lg:max-w-xl">
            <form onSubmit={handleSearch} className="flex items-center gap-1.5">
              <div className="relative flex-1">
                <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-muted-foreground" />
                <Input
                  value={searchTerm}
                  onFocus={() => setSuggestionsOpen(true)}
                  onChange={(e) => {
                    setSearchTerm(e.target.value);
                    setSuggestionsOpen(true);
                  }}
                  onKeyDown={(e) => {
                    if (e.key === "Escape") {
                      setSuggestionsOpen(false);
                    }
                  }}
                  placeholder="Search products, brands, or SKUs..."
                  aria-label="Search products"
                  className="pl-9"
                />
              </div>
              <Button type="submit" variant="secondary" size="sm">
                Search
              </Button>
            </form>

            {suggestionsOpen && debouncedQuery.length >= 2 && (suggestionsQuery.data?.content?.length ?? 0) > 0 && (
              <div
                role="listbox"
                aria-label="Search suggestions"
                className="absolute left-0 right-0 top-full z-50 mt-1.5 overflow-hidden rounded-lg border border-border bg-card shadow-lg"
              >
                {suggestionsQuery.data!.content.map((item) => (
                  <Link
                    key={item.id}
                    to={`/products/${item.slug}`}
                    onClick={() => setSuggestionsOpen(false)}
                    className="flex items-center justify-between gap-3 px-3 py-2 text-sm transition-colors hover:bg-secondary"
                  >
                    <div className="flex min-w-0 items-center gap-2.5">
                      <div className="h-9 w-9 shrink-0 overflow-hidden rounded border border-border bg-muted">
                        <ProductImage
                          src={item.images?.[0]?.url}
                          alt={item.title}
                          hint={item.sku}
                          lazy={false}
                        />
                      </div>
                      <div className="min-w-0">
                        <p className="truncate font-medium text-foreground">{item.title}</p>
                        <p className="truncate font-mono text-[11px] text-muted-foreground">
                          {item.brand || "Seller"} · {item.sku}
                        </p>
                      </div>
                    </div>
                    <span className="shrink-0 font-mono text-xs font-semibold tabular-nums text-foreground">
                      {formatMoney(item.price, item.currency)}
                    </span>
                  </Link>
                ))}
              </div>
            )}
          </div>

          {/* Right: Actions */}
          <div className="order-2 flex items-center gap-2 lg:order-3">
            {hasRole("SELLER") && (
              <Link
                to="/seller/dashboard"
                className={cn(buttonVariants({ variant: "outline", size: "sm" }), "hidden lg:inline-flex")}
              >
                <Store className="h-3.5 w-3.5" />
                Seller Portal
              </Link>
            )}
            {hasAnyRole(["ADMIN", "OPERATIONS"]) && (
              <Link
                to="/admin/dashboard"
                className={cn(buttonVariants({ variant: "outline", size: "sm" }), "hidden lg:inline-flex")}
              >
                <ShieldCheck className="h-3.5 w-3.5" />
                Admin
              </Link>
            )}

            <button
              type="button"
              onClick={toggleTheme}
              aria-label={`Switch to ${theme === "dark" ? "light" : "dark"} mode`}
              className="inline-flex h-9 w-9 items-center justify-center rounded-md border border-border bg-card text-foreground transition-colors hover:bg-secondary focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
            >
              {theme === "dark" ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
            </button>

            <NotificationBell />

            <Link
              to="/cart"
              aria-label="Shopping cart"
              className={cn(buttonVariants({ variant: "outline", size: "sm" }), "relative px-3")}
            >
              <ShoppingCart className="h-4 w-4" />
              <span className="hidden sm:inline">Cart</span>
              {cart && cart.totalQuantity > 0 && (
                <span className="rounded-full bg-primary px-1.5 py-0.5 font-mono text-[10px] font-semibold tabular-nums text-primary-foreground">
                  {cart.totalQuantity}
                </span>
              )}
            </Link>

            {isAuthenticated && user ? (
              <div className="hidden items-center gap-1 lg:flex">
                <Link to="/orders" className={buttonVariants({ variant: "ghost", size: "sm" })}>
                  <Package className="h-4 w-4" />
                  Orders
                </Link>
                <Link to="/profile" className={buttonVariants({ variant: "ghost", size: "sm" })}>
                  <User className="h-4 w-4" />
                  <span className="max-w-[90px] truncate">{user.fullName.split(" ")[0]}</span>
                </Link>
                <Button
                  variant="ghost"
                  size="icon"
                  onClick={() => logout()}
                  aria-label="Sign out"
                  title="Sign out"
                >
                  <LogOut className="h-4 w-4" />
                </Button>
              </div>
            ) : (
              <div className="hidden items-center gap-2 lg:flex">
                <Link to="/login" className={buttonVariants({ variant: "outline", size: "sm" })}>
                  Sign In
                </Link>
                <Link to="/register" className={buttonVariants({ variant: "default", size: "sm" })}>
                  Register
                </Link>
              </div>
            )}
          </div>
        </div>

        {/* Desktop Secondary Navigation Bar */}
        <nav
          aria-label="Storefront navigation"
          className="hidden border-t border-border/70 bg-background/70 lg:block"
        >
          <div className="mx-auto flex max-w-7xl items-center gap-6 px-6 py-2 text-xs font-medium">
            <Link to="/products" className="text-primary transition-colors hover:text-primary-hover">
              All Products
            </Link>
            {(categories ?? []).slice(0, 6).map((cat) => (
              <Link
                key={cat.id}
                to={`/products?category=${encodeURIComponent(cat.slug)}`}
                className="text-muted-foreground transition-colors hover:text-foreground"
              >
                {cat.name}
              </Link>
            ))}
            <Link
              to="/products?sort=price"
              className="text-muted-foreground transition-colors hover:text-foreground"
            >
              Deals &amp; Value
            </Link>
            <Link
              to="/profile"
              className="ml-auto font-semibold text-accent transition-colors hover:underline"
            >
              Become a Seller →
            </Link>
          </div>
        </nav>
      </header>

      {/* Mobile Navigation Drawer */}
      <Sheet open={mobileMenuOpen} onClose={() => setMobileMenuOpen(false)} title="Menu" side="left">
        <div className="flex flex-col space-y-5 text-sm">
          <div className="space-y-1.5">
            <p className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Browse</p>
            <Link to="/" onClick={() => setMobileMenuOpen(false)} className="block rounded-md px-3 py-2 hover:bg-secondary">
              Homepage
            </Link>
            <Link to="/products" onClick={() => setMobileMenuOpen(false)} className="block rounded-md px-3 py-2 font-medium text-primary hover:bg-secondary">
              All Products
            </Link>
            <Link to="/products?sort=price" onClick={() => setMobileMenuOpen(false)} className="block rounded-md px-3 py-2 hover:bg-secondary">
              Deals &amp; Value
            </Link>
          </div>

          {(categories?.length ?? 0) > 0 && (
            <div className="space-y-1.5">
              <p className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Categories</p>
              {categories!.map((cat) => (
                <Link
                  key={cat.id}
                  to={`/products?category=${encodeURIComponent(cat.slug)}`}
                  onClick={() => setMobileMenuOpen(false)}
                  className="block rounded-md px-3 py-1.5 text-muted-foreground hover:bg-secondary hover:text-foreground"
                >
                  {cat.name}
                </Link>
              ))}
            </div>
          )}

          <div className="space-y-2 border-t border-border pt-4">
            <p className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Account</p>
            {isAuthenticated && user ? (
              <>
                <Link to="/orders" onClick={() => setMobileMenuOpen(false)} className="flex items-center gap-2 rounded-md px-3 py-2 hover:bg-secondary">
                  <Package className="h-4 w-4" /> My Orders
                </Link>
                <Link to="/addresses" onClick={() => setMobileMenuOpen(false)} className="flex items-center gap-2 rounded-md px-3 py-2 hover:bg-secondary">
                  <MapPin className="h-4 w-4" /> Addresses
                </Link>
                <Link to="/profile" onClick={() => setMobileMenuOpen(false)} className="flex items-center gap-2 rounded-md px-3 py-2 hover:bg-secondary">
                  <User className="h-4 w-4" /> Profile &amp; Seller Application
                </Link>
                {hasRole("SELLER") && (
                  <Link to="/seller/dashboard" onClick={() => setMobileMenuOpen(false)} className="flex items-center gap-2 rounded-md px-3 py-2 font-medium text-primary hover:bg-secondary">
                    <Store className="h-4 w-4" /> Seller Portal
                  </Link>
                )}
                {hasAnyRole(["ADMIN", "OPERATIONS"]) && (
                  <Link to="/admin/dashboard" onClick={() => setMobileMenuOpen(false)} className="flex items-center gap-2 rounded-md px-3 py-2 font-medium text-primary hover:bg-secondary">
                    <ShieldCheck className="h-4 w-4" /> Admin Console
                  </Link>
                )}
                <Button
                  variant="outline"
                  className="w-full justify-start"
                  onClick={() => {
                    logout();
                    setMobileMenuOpen(false);
                  }}
                >
                  <LogOut className="h-4 w-4" /> Sign Out
                </Button>
              </>
            ) : (
              <div className="flex flex-col gap-2">
                <Link
                  to="/login"
                  onClick={() => setMobileMenuOpen(false)}
                  className={cn(buttonVariants({ variant: "outline" }), "w-full")}
                >
                  Sign In
                </Link>
                <Link
                  to="/register"
                  onClick={() => setMobileMenuOpen(false)}
                  className={cn(buttonVariants({ variant: "default" }), "w-full")}
                >
                  Create Account
                </Link>
              </div>
            )}
          </div>
        </div>
      </Sheet>

      <main id="main-content" tabIndex={-1} className="mx-auto w-full max-w-7xl flex-1 px-4 py-6 outline-none sm:px-6">{children}</main>

      <StorefrontFooter />
    </div>
  );
}
