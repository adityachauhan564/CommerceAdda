import { useQuery } from "@tanstack/react-query";
import { Boxes, DollarSign, Package, ShoppingBag } from "lucide-react";
import { Link } from "react-router-dom";
import { EmptyState, ErrorAlert, TableSkeleton } from "@/components/common/AsyncState";
import { MetricCard } from "@/components/common/MetricCard";
import { PageHeader } from "@/components/common/PageHeader";
import { StatusBadge } from "@/components/common/StatusBadge";
import { SellerPortalLayout } from "@/components/layout/PortalLayouts";
import { buttonVariants } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow, TableWrapper } from "@/components/ui/table";
import { formatDateTime, formatMoney } from "@/lib/format";
import { catalogApi, inventoryApi, orderApi } from "@/services/api";

export function SellerDashboardPage() {
  const productsQuery = useQuery({
    queryKey: ["seller", "products", "summary"],
    queryFn: () => catalogApi.listSellerProducts({ page: 0, size: 50 }),
  });
  const inventoryQuery = useQuery({
    queryKey: ["seller", "inventory", "summary"],
    queryFn: () => inventoryApi.listSellerInventory(0, 50),
  });
  const ordersQuery = useQuery({
    queryKey: ["seller", "orders", "summary"],
    queryFn: () => orderApi.listSellerSubOrders("", 0, 20),
  });

  const subOrders = ordersQuery.data?.content ?? [];
  const totalRevenue = subOrders
    .filter((o) => o.status !== "CANCELLED")
    .reduce((sum, o) => sum + Number(o.totalAmount || 0), 0);
  const pendingOrders = subOrders.filter((o) => ["CONFIRMED", "PACKING"].includes(o.status)).length;
  const lowStockCount = (inventoryQuery.data?.content ?? []).filter((i) => i.availableQty <= 5).length;

  return (
    <SellerPortalLayout>
      <div className="space-y-6">
        <PageHeader
          title="Seller Overview"
          description="Live catalog listings, stock alerts, and sub-order fulfillment queues."
          actions={
            <Link to="/seller/products" className={buttonVariants({ variant: "default", size: "sm" })}>
              Manage Products
            </Link>
          }
        />

        {(productsQuery.isError || inventoryQuery.isError || ordersQuery.isError) && (
          <ErrorAlert
            error={productsQuery.error || inventoryQuery.error || ordersQuery.error}
            onRetry={() => {
              productsQuery.refetch();
              inventoryQuery.refetch();
              ordersQuery.refetch();
            }}
          />
        )}

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <MetricCard
            label="Sub-Order Revenue"
            value={formatMoney(totalRevenue)}
            helper="Excludes cancelled orders"
            icon={<DollarSign className="h-4 w-4 text-primary" />}
          />
          <MetricCard
            label="To Fulfill"
            value={pendingOrders}
            helper="Confirmed or packing"
            icon={<Package className="h-4 w-4 text-primary" />}
          />
          <MetricCard
            label="Catalog Listings"
            value={productsQuery.data?.totalElements ?? 0}
            helper="Total SKUs owned"
            icon={<ShoppingBag className="h-4 w-4 text-primary" />}
          />
          <MetricCard
            label="Low Stock SKUs"
            value={lowStockCount}
            helper="5 or fewer available"
            icon={<Boxes className="h-4 w-4 text-warning" />}
            valueClassName="text-warning"
          />
        </div>

        <Card>
          <CardHeader className="flex flex-row items-center justify-between">
            <CardTitle>Recent Sub-Orders</CardTitle>
            <Link to="/seller/orders" className="text-xs font-medium text-primary hover:underline">
              View all
            </Link>
          </CardHeader>
          <CardContent>
            {ordersQuery.isLoading ? (
              <TableSkeleton rows={4} />
            ) : subOrders.length === 0 ? (
              <EmptyState
                icon={<Package className="h-5 w-5" />}
                title="No sub-orders yet"
                description="Confirmed customer checkouts containing your listings appear here automatically."
              />
            ) : (
              <TableWrapper>
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>Sub-Order #</TableHead>
                      <TableHead>Date</TableHead>
                      <TableHead>Status</TableHead>
                      <TableHead className="text-right">Total</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {subOrders.slice(0, 6).map((sub) => (
                      <TableRow key={sub.id}>
                        <TableCell className="font-mono text-xs font-semibold">{sub.subOrderNumber}</TableCell>
                        <TableCell className="text-xs text-muted-foreground">{formatDateTime(sub.createdAt)}</TableCell>
                        <TableCell>
                          <StatusBadge status={sub.status} />
                        </TableCell>
                        <TableCell className="text-right font-mono font-semibold tabular-nums">
                          {formatMoney(sub.totalAmount, sub.currency)}
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </TableWrapper>
            )}
          </CardContent>
        </Card>
      </div>
    </SellerPortalLayout>
  );
}
