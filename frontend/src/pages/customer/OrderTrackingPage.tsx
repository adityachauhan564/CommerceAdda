import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ArrowLeft, Ban, CheckCircle2, Clock } from "lucide-react";
import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import { ErrorAlert, TableSkeleton } from "@/components/common/AsyncState";
import { StatusBadge } from "@/components/common/StatusBadge";
import { StorefrontLayout } from "@/components/layout/StorefrontLayout";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { AlertDialog } from "@/components/ui/dialog";
import { useToast } from "@/contexts/ToastContext";
import { toApiError } from "@/lib/errors";
import { formatDateTime, formatMoney, shortId } from "@/lib/format";
import { orderApi } from "@/services/api";

export function OrderTrackingPage() {
  const { id = "" } = useParams();
  const queryClient = useQueryClient();
  const { toast } = useToast();
  const [confirmCancelOpen, setConfirmCancelOpen] = useState(false);

  const orderQuery = useQuery({
    queryKey: ["orders", id],
    queryFn: () => orderApi.getMyOrder(id),
    enabled: Boolean(id),
  });

  const cancelMutation = useMutation({
    mutationFn: () => orderApi.cancelOrder(id, "Cancelled by customer from order tracking"),
    onSuccess: (updated) => {
      queryClient.setQueryData(["orders", id], updated);
      queryClient.invalidateQueries({ queryKey: ["orders", "me"] });
      setConfirmCancelOpen(false);
      toast({ title: "Order cancelled", description: "Reserved stock has been released.", variant: "info" });
    },
    onError: (err) => toast({ title: "Cannot cancel order", description: toApiError(err).message, variant: "error" }),
  });

  const order = orderQuery.data;
  const cancellable = order && ["PENDING", "INVENTORY_RESERVED", "PAYMENT_PENDING"].includes(order.status);

  return (
    <StorefrontLayout>
      <div className="space-y-6">
        <Link to="/orders" className="inline-flex items-center gap-1.5 text-sm text-muted-foreground hover:text-foreground">
          <ArrowLeft className="h-4 w-4" />
          Back to Orders
        </Link>

        {orderQuery.isLoading ? (
          <TableSkeleton rows={6} />
        ) : orderQuery.isError ? (
          <ErrorAlert error={orderQuery.error} onRetry={() => orderQuery.refetch()} />
        ) : order ? (
          <>
            <div className="flex flex-wrap items-start justify-between gap-4">
              <div>
                <div className="flex items-center gap-3">
                  <h1 className="font-mono text-2xl font-bold">{order.orderNumber}</h1>
                  <StatusBadge status={order.status} />
                </div>
                <p className="mt-1 font-mono text-xs text-muted-foreground">
                  Placed {formatDateTime(order.createdAt)} · Correlation ID: {order.correlationId || "—"}
                </p>
              </div>
              {cancellable && (
                <Button variant="destructive" size="sm" onClick={() => setConfirmCancelOpen(true)}>
                  <Ban className="h-3.5 w-3.5" />
                  Cancel Order
                </Button>
              )}
            </div>

            {order.status === "PAYMENT_UNKNOWN" && (
              <div className="rounded-lg border border-warning/40 bg-warning/10 p-4 text-sm">
                <p className="font-semibold">Payment Confirmation Pending Reconciliation</p>
                <p className="mt-1 text-xs text-muted-foreground">
                  The payment provider timed out before returning a final response. Automated reconciliation will verify the charge cleanly without double billing.
                </p>
              </div>
            )}

            <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
              {/* Seller Sub-Orders */}
              <div className="space-y-4 lg:col-span-2">
                {(order.sellerSubOrders ?? []).map((sub) => (
                  <Card key={sub.id}>
                    <CardHeader className="border-b border-border/70 py-3">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <div>
                          <CardTitle className="font-mono text-sm">{sub.subOrderNumber}</CardTitle>
                          <p className="text-xs font-mono text-muted-foreground">Seller {shortId(sub.sellerId)}</p>
                        </div>
                        <div className="flex items-center gap-2">
                          <StatusBadge status={sub.status} />
                          <span className="font-mono text-sm font-semibold tabular-nums">
                            {formatMoney(sub.totalAmount, sub.currency)}
                          </span>
                        </div>
                      </div>
                    </CardHeader>
                    <CardContent className="space-y-3 pt-4">
                      {sub.trackingNumber && (
                        <p className="rounded bg-muted/60 px-3 py-1.5 font-mono text-xs">
                          Tracking: {sub.carrier || "Carrier"} · {sub.trackingNumber}
                        </p>
                      )}
                      <div className="divide-y divide-border text-sm">
                        {sub.items.map((item) => (
                          <div key={item.id} className="flex items-center justify-between py-2">
                            <div>
                              <p className="font-medium">{item.title}</p>
                              <p className="font-mono text-xs text-muted-foreground">
                                SKU: {item.sku} · Qty {item.quantity}
                              </p>
                            </div>
                            <span className="font-mono tabular-nums">{formatMoney(item.lineTotal, item.currency)}</span>
                          </div>
                        ))}
                      </div>
                    </CardContent>
                  </Card>
                ))}
              </div>

              {/* Timeline & Summary */}
              <div className="space-y-4">
                <Card>
                  <CardHeader>
                    <CardTitle className="text-base">Saga & Status Timeline</CardTitle>
                  </CardHeader>
                  <CardContent className="space-y-3 text-xs">
                    {order.saga && (
                      <div className="rounded-md bg-muted/50 p-2.5 font-mono">
                        Step: {order.saga.currentStep} ({order.saga.status})
                      </div>
                    )}
                    {(order.statusHistory ?? []).map((entry) => (
                      <div key={entry.id} className="flex items-start gap-2.5">
                        {entry.toStatus === "CONFIRMED" ? (
                          <CheckCircle2 className="mt-0.5 h-3.5 w-3.5 text-success shrink-0" />
                        ) : (
                          <Clock className="mt-0.5 h-3.5 w-3.5 text-primary shrink-0" />
                        )}
                        <div>
                          <p className="font-medium">{entry.toStatus}</p>
                          {entry.reason && <p className="text-muted-foreground">{entry.reason}</p>}
                          <p className="font-mono text-[11px] text-muted-foreground">
                            {formatDateTime(entry.createdAt)}
                          </p>
                        </div>
                      </div>
                    ))}
                  </CardContent>
                </Card>

                <Card>
                  <CardHeader>
                    <CardTitle className="text-base">Payment & Delivery</CardTitle>
                  </CardHeader>
                  <CardContent className="space-y-3 text-xs">
                    <div className="space-y-1">
                      <div className="flex justify-between">
                        <span className="text-muted-foreground">Method</span>
                        <span className="font-mono">{order.paymentMethod}</span>
                      </div>
                      <div className="flex justify-between">
                        <span className="text-muted-foreground">Subtotal</span>
                        <span className="font-mono tabular-nums">{formatMoney(order.subtotalAmount, order.currency)}</span>
                      </div>
                      <div className="flex justify-between">
                        <span className="text-muted-foreground">Tax</span>
                        <span className="font-mono tabular-nums">{formatMoney(order.taxAmount, order.currency)}</span>
                      </div>
                      <div className="flex justify-between border-t border-border pt-1.5 text-sm font-semibold">
                        <span>Total</span>
                        <span className="font-mono tabular-nums">{formatMoney(order.totalAmount, order.currency)}</span>
                      </div>
                    </div>
                    {order.shippingAddress && (
                      <div className="border-t border-border pt-2.5">
                        <p className="font-semibold">{order.shippingAddress.recipientName}</p>
                        <p className="text-muted-foreground">
                          {order.shippingAddress.line1}, {order.shippingAddress.city}, {order.shippingAddress.state}{" "}
                          {order.shippingAddress.postalCode}
                        </p>
                      </div>
                    )}
                  </CardContent>
                </Card>
              </div>
            </div>
          </>
        ) : null}
      </div>

      <AlertDialog
        open={confirmCancelOpen}
        onClose={() => setConfirmCancelOpen(false)}
        onConfirm={() => cancelMutation.mutate()}
        title="Cancel this order?"
        description="Cancelling releases any reserved inventory back to stock."
        confirmLabel="Cancel Order"
        isLoading={cancelMutation.isPending}
      />
    </StorefrontLayout>
  );
}
