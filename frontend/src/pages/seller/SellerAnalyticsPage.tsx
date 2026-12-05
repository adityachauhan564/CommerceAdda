import { useQuery } from "@tanstack/react-query";
import { BarChart3 } from "lucide-react";
import { EmptyState, ErrorAlert, TableSkeleton } from "@/components/common/AsyncState";
import { PageHeader } from "@/components/common/PageHeader";
import { SellerPortalLayout } from "@/components/layout/PortalLayouts";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { formatMoney } from "@/lib/format";
import { inventoryApi, orderApi } from "@/services/api";

export function SellerAnalyticsPage() {
  const ordersQuery = useQuery({
    queryKey: ["seller", "orders", "analytics"],
    queryFn: () => orderApi.listSellerSubOrders("", 0, 100),
  });
  const inventoryQuery = useQuery({
    queryKey: ["seller", "inventory", "analytics"],
    queryFn: () => inventoryApi.listSellerInventory(0, 50),
  });

  const subOrders = ordersQuery.data?.content ?? [];
  const inventoryItems = inventoryQuery.data?.content ?? [];
  const totalOrders = subOrders.length;
  const gmv = subOrders
    .filter((o) => o.status !== "CANCELLED")
    .reduce((acc, o) => acc + Number(o.totalAmount || 0), 0);
  const statusCounts = subOrders.reduce<Record<string, number>>((acc, o) => {
    acc[o.status] = (acc[o.status] ?? 0) + 1;
    return acc;
  }, {});

  return (
    <SellerPortalLayout>
      <div className="space-y-6">
        <PageHeader
          title="Seller Analytics"
          description="Live order volume breakdown and stock utilization metrics from backend records."
        />

        {(ordersQuery.isError || inventoryQuery.isError) && (
          <ErrorAlert error={ordersQuery.error || inventoryQuery.error} />
        )}

        {ordersQuery.isLoading || inventoryQuery.isLoading ? (
          <TableSkeleton rows={4} />
        ) : (
          <div className="grid grid-cols-1 gap-6 md:grid-cols-2">
            <Card>
              <CardHeader>
                <CardTitle>Sub-Order Fulfillment Breakdown</CardTitle>
              </CardHeader>
              <CardContent className="space-y-3">
                {totalOrders === 0 ? (
                  <EmptyState
                    icon={<BarChart3 className="h-5 w-5" />}
                    title="No order analytics yet"
                    description="Fulfillment distribution appears once customers place orders containing your products."
                  />
                ) : (
                  <>
                    <p className="font-mono text-2xl font-bold tabular-nums">{formatMoney(gmv)}</p>
                    <p className="text-xs text-muted-foreground">Across {totalOrders} total sub-orders</p>
                    <div className="space-y-2.5 pt-2">
                      {["CONFIRMED", "PACKING", "SHIPPED", "DELIVERED", "CANCELLED"].map((status) => {
                        const count = statusCounts[status] ?? 0;
                        const pct = totalOrders > 0 ? Math.round((count / totalOrders) * 100) : 0;
                        return (
                          <div key={status} className="space-y-1 text-xs">
                            <div className="flex justify-between font-mono">
                              <span>{status}</span>
                              <span className="tabular-nums">{count} ({pct}%)</span>
                            </div>
                            <div className="h-2 w-full overflow-hidden rounded-full bg-secondary">
                              <div className="h-full bg-primary" style={{ width: `${pct}%` }} />
                            </div>
                          </div>
                        );
                      })}
                    </div>
                  </>
                )}
              </CardContent>
            </Card>

            <Card>
              <CardHeader>
                <CardTitle>Top SKU Stock Utilization</CardTitle>
              </CardHeader>
              <CardContent className="space-y-3">
                {inventoryItems.length === 0 ? (
                  <EmptyState
                    title="No SKU inventory initialized"
                    description="Stock allocation ratios appear once inventory SKUs are active."
                  />
                ) : (
                  inventoryItems.slice(0, 6).map((item) => {
                    const total = item.availableQty + item.reservedQty;
                    const reservedPct = total > 0 ? Math.round((item.reservedQty / total) * 100) : 0;
                    return (
                      <div key={item.productId} className="space-y-1 text-xs">
                        <div className="flex justify-between font-mono">
                          <span>{item.sku}</span>
                          <span className="tabular-nums">
                            {item.availableQty} avail · {item.reservedQty} reserved
                          </span>
                        </div>
                        <div className="h-2 w-full overflow-hidden rounded-full bg-secondary">
                          <div className="h-full bg-warning" style={{ width: `${reservedPct}%` }} />
                        </div>
                      </div>
                    );
                  })
                )}
              </CardContent>
            </Card>
          </div>
        )}
      </div>
    </SellerPortalLayout>
  );
}
