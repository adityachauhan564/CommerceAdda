import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AlertTriangle, ArrowRight, Minus, Plus, ShoppingCart, Store, Trash2 } from "lucide-react";
import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { EmptyState, ErrorAlert, TableSkeleton } from "@/components/common/AsyncState";
import { Breadcrumbs } from "@/components/common/Breadcrumbs";
import { PageHeader } from "@/components/common/PageHeader";
import { ProductImage } from "@/components/common/ProductImage";
import { StatusBadge } from "@/components/common/StatusBadge";
import { StorefrontLayout } from "@/components/layout/StorefrontLayout";
import { Button, buttonVariants } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { AlertDialog } from "@/components/ui/dialog";
import { useToast } from "@/contexts/ToastContext";
import { toApiError } from "@/lib/errors";
import { formatMoney, shortId } from "@/lib/format";
import { cartApi } from "@/services/api";

export function CartPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { toast } = useToast();
  const [confirmClearOpen, setConfirmClearOpen] = useState(false);

  const cartQuery = useQuery({
    queryKey: ["cart"],
    queryFn: cartApi.getCart,
  });

  const updateMutation = useMutation({
    mutationFn: ({ productId, quantity }: { productId: string; quantity: number }) =>
      cartApi.updateItem(productId, quantity),
    onSuccess: (updated) => queryClient.setQueryData(["cart"], updated),
    onError: (err) => toast({ title: "Update failed", description: toApiError(err).message, variant: "error" }),
  });

  const removeMutation = useMutation({
    mutationFn: (productId: string) => cartApi.removeItem(productId),
    onSuccess: (updated) => {
      queryClient.setQueryData(["cart"], updated);
      toast({ title: "Item removed", variant: "info" });
    },
    onError: (err) => toast({ title: "Remove failed", description: toApiError(err).message, variant: "error" }),
  });

  const clearMutation = useMutation({
    mutationFn: cartApi.clearCart,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["cart"] });
      setConfirmClearOpen(false);
      toast({ title: "Cart cleared", variant: "info" });
    },
  });

  const cart = cartQuery.data;
  const hasUnavailable = Boolean(cart?.items.some((i) => !i.availableForCheckout));

  return (
    <StorefrontLayout>
      <div className="space-y-6 pb-6">
        <Breadcrumbs items={[{ label: "Home", to: "/" }, { label: "Shopping Cart" }]} />

        <PageHeader
          title="Shopping Cart"
          description="Items are organized by independent seller so each seller fulfills its own sub-order."
          actions={
            cart &&
            cart.items.length > 0 && (
              <Button variant="outline" size="sm" onClick={() => setConfirmClearOpen(true)}>
                <Trash2 className="h-3.5 w-3.5" />
                Clear Cart
              </Button>
            )
          }
        />

        {cartQuery.isLoading ? (
          <TableSkeleton rows={4} />
        ) : cartQuery.isError ? (
          <ErrorAlert error={cartQuery.error} onRetry={() => cartQuery.refetch()} />
        ) : !cart || cart.items.length === 0 ? (
          <EmptyState
            icon={<ShoppingCart className="h-6 w-6" />}
            title="Your cart is empty"
            description="Browse products from independent CommerceAdda sellers to start building your order."
            action={
              <Link to="/products" className={buttonVariants()}>
                Browse Products
              </Link>
            }
          />
        ) : (
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
            <div className="space-y-4 lg:col-span-8">
              {hasUnavailable && (
                <div className="flex items-start gap-2.5 rounded-lg border border-warning/40 bg-warning/10 p-3.5 text-sm">
                  <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-warning" />
                  <p>Some items exceed available warehouse stock or became unavailable. Adjust quantities before checkout.</p>
                </div>
              )}

              {cart.sellerGroups.map((group) => (
                <Card key={group.sellerId}>
                  <CardHeader className="border-b border-border/70 bg-muted/30 py-3">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex items-center gap-2">
                        <Store className="h-4 w-4 text-primary" />
                        <CardTitle className="font-mono text-sm">Seller {shortId(group.sellerId)}</CardTitle>
                      </div>
                      <span className="font-mono text-sm font-semibold tabular-nums text-navy">
                        Seller Subtotal: {formatMoney(group.subtotal, cart.currency)}
                      </span>
                    </div>
                  </CardHeader>

                  <CardContent className="divide-y divide-border p-0">
                    {group.items.map((item) => (
                      <div key={item.productId} className="flex flex-wrap items-center justify-between gap-4 p-4">
                        <div className="flex min-w-0 flex-1 items-center gap-3.5">
                          <Link
                            to={`/products/${item.slug}`}
                            className="h-16 w-16 shrink-0 overflow-hidden rounded-md border border-border bg-muted"
                          >
                            <ProductImage
                              src={item.imageUrl}
                              alt={item.title}
                              hint={`${item.title} ${item.sku}`}
                              lazy={false}
                            />
                          </Link>
                          <div className="min-w-0">
                            <Link
                              to={`/products/${item.slug}`}
                              className="line-clamp-2 text-sm font-semibold text-foreground hover:text-primary"
                            >
                              {item.title}
                            </Link>
                            <div className="mt-1 flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
                              <span className="font-mono">SKU: {item.sku}</span>
                              <span>·</span>
                              <span className="font-mono tabular-nums">
                                {formatMoney(item.unitPrice, item.currency)} each
                              </span>
                              {!item.availableForCheckout && (
                                <StatusBadge status="OUT_OF_STOCK" label={`Available: ${item.availableQty}`} />
                              )}
                            </div>
                          </div>
                        </div>

                        <div className="flex items-center gap-3">
                          <div className="flex items-center rounded-md border border-border bg-card">
                            <button
                              type="button"
                              aria-label={`Decrease quantity for ${item.title}`}
                              disabled={item.quantity <= 1 || updateMutation.isPending}
                              onClick={() => updateMutation.mutate({ productId: item.productId, quantity: item.quantity - 1 })}
                              className="p-1.5 hover:bg-secondary disabled:opacity-40"
                            >
                              <Minus className="h-3.5 w-3.5" />
                            </button>
                            <span className="w-8 text-center font-mono text-xs font-medium tabular-nums">{item.quantity}</span>
                            <button
                              type="button"
                              aria-label={`Increase quantity for ${item.title}`}
                              disabled={item.quantity >= Math.min(99, item.availableQty) || updateMutation.isPending}
                              onClick={() => updateMutation.mutate({ productId: item.productId, quantity: item.quantity + 1 })}
                              className="p-1.5 hover:bg-secondary disabled:opacity-40"
                            >
                              <Plus className="h-3.5 w-3.5" />
                            </button>
                          </div>

                          <span className="w-24 text-right font-mono text-sm font-bold tabular-nums text-navy">
                            {formatMoney(item.lineTotal, item.currency)}
                          </span>

                          <Button
                            variant="ghost"
                            size="icon"
                            aria-label={`Remove ${item.title}`}
                            onClick={() => removeMutation.mutate(item.productId)}
                          >
                            <Trash2 className="h-4 w-4 text-destructive" />
                          </Button>
                        </div>
                      </div>
                    ))}
                  </CardContent>
                </Card>
              ))}
            </div>

            <div className="lg:col-span-4">
              <Card className="sticky top-24">
                <CardHeader>
                  <CardTitle>Order Summary</CardTitle>
                </CardHeader>
                <CardContent className="space-y-4">
                  <div className="space-y-2 text-sm">
                    <div className="flex justify-between">
                      <span className="text-muted-foreground">Items ({cart.totalQuantity})</span>
                      <span className="font-mono tabular-nums">{formatMoney(cart.grandTotal, cart.currency)}</span>
                    </div>
                    <div className="flex justify-between">
                      <span className="text-muted-foreground">Seller Sub-Orders</span>
                      <span className="font-mono tabular-nums">{cart.sellerGroups.length}</span>
                    </div>
                    <div className="flex justify-between border-t border-border pt-2.5 font-semibold text-navy">
                      <span>Estimated Subtotal</span>
                      <span className="font-mono text-base tabular-nums">{formatMoney(cart.grandTotal, cart.currency)}</span>
                    </div>
                    <p className="text-[11px] text-muted-foreground">
                      Final tax &amp; shipping charges are calculated at checkout before Saga payment execution.
                    </p>
                  </div>

                  <Button
                    className="w-full"
                    size="lg"
                    disabled={hasUnavailable}
                    onClick={() => navigate("/checkout")}
                  >
                    Proceed to Checkout
                    <ArrowRight className="h-4 w-4" />
                  </Button>
                </CardContent>
              </Card>
            </div>
          </div>
        )}
      </div>

      <AlertDialog
        open={confirmClearOpen}
        onClose={() => setConfirmClearOpen(false)}
        onConfirm={() => clearMutation.mutate()}
        title="Clear shopping cart?"
        description="All items across all seller groups will be removed from your cart."
        confirmLabel="Clear Cart"
        isLoading={clearMutation.isPending}
      />
    </StorefrontLayout>
  );
}
