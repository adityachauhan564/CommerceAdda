import { useQuery } from "@tanstack/react-query";
import { AlertTriangle, CreditCard, DollarSign, Package, Store } from "lucide-react";
import { Link } from "react-router-dom";
import { EmptyState, ErrorAlert, TableSkeleton } from "@/components/common/AsyncState";
import { MetricCard } from "@/components/common/MetricCard";
import { PageHeader } from "@/components/common/PageHeader";
import { StatusBadge } from "@/components/common/StatusBadge";
import { AdminPortalLayout } from "@/components/layout/PortalLayouts";
import { buttonVariants } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { formatMoney } from "@/lib/format";
import { orderApi, paymentApi, userApi } from "@/services/api";

export function AdminDashboardPage() {
  const ordersQuery = useQuery({
    queryKey: ["admin", "orders", "summary"],
    queryFn: () => orderApi.listAdminOrders("", 0, 20),
  });
  const pendingSellersQuery = useQuery({
    queryKey: ["admin", "sellers", "PENDING_APPROVAL"],
    queryFn: () => userApi.listAdminSellers("PENDING_APPROVAL", 0, 10),
  });
  const unknownPaymentsQuery = useQuery({
    queryKey: ["admin", "payments", "UNKNOWN"],
    queryFn: () => paymentApi.listAdminPayments("UNKNOWN", 0, 10),
  });

  const orders = ordersQuery.data?.content ?? [];
  const pendingSellers = pendingSellersQuery.data?.content ?? [];
  const gmv = orders
    .filter((o) => o.status === "CONFIRMED")
    .reduce((sum, o) => sum + Number(o.totalAmount || 0), 0);
  const stuckOrders = orders.filter((o) => o.status === "PAYMENT_UNKNOWN" || o.status === "COMPENSATING");

  return (
    <AdminPortalLayout>
      <div className="space-y-6">
        <PageHeader
          title="Platform Overview"
          description="Real-time GMV, seller approval queue, Saga health, and payment reconciliation."
          actions={
            <Link to="/admin/monitoring" className={buttonVariants({ variant: "outline", size: "sm" })}>
              System Monitoring
            </Link>
          }
        />

        {(ordersQuery.isError || pendingSellersQuery.isError || unknownPaymentsQuery.isError) && (
          <ErrorAlert
            error={ordersQuery.error || pendingSellersQuery.error || unknownPaymentsQuery.error}
            onRetry={() => {
              ordersQuery.refetch();
              pendingSellersQuery.refetch();
              unknownPaymentsQuery.refetch();
            }}
          />
        )}

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <MetricCard
            label="Confirmed GMV (Recent)"
            value={formatMoney(gmv)}
            helper="From latest 20 orders"
            icon={<DollarSign className="h-4 w-4 text-success" />}
          />
          <MetricCard
            label="Pending Seller Queue"
            value={pendingSellersQuery.data?.totalElements ?? 0}
            helper="Awaiting review"
            icon={<Store className="h-4 w-4 text-warning" />}
            valueClassName="text-warning"
          />
          <MetricCard
            label="Stuck / Unknown Orders"
            value={stuckOrders.length}
            helper="Needs Saga check"
            icon={<AlertTriangle className="h-4 w-4 text-warning" />}
            valueClassName="text-warning"
          />
          <MetricCard
            label="UNKNOWN Payments"
            value={unknownPaymentsQuery.data?.totalElements ?? 0}
            helper="Reconciliation candidates"
            icon={<CreditCard className="h-4 w-4 text-destructive" />}
          />
        </div>

        <div className="grid grid-cols-1 gap-6 md:grid-cols-2">
          <Card>
            <CardHeader className="flex flex-row items-center justify-between">
              <CardTitle>Seller Onboarding Queue</CardTitle>
              <Link to="/admin/sellers" className={buttonVariants({ variant: "outline", size: "sm" })}>
                Review Queue
              </Link>
            </CardHeader>
            <CardContent className="space-y-2 text-sm">
              {pendingSellersQuery.isLoading ? (
                <TableSkeleton rows={3} />
              ) : pendingSellers.length === 0 ? (
                <EmptyState
                  icon={<Store className="h-5 w-5" />}
                  title="Queue is clear"
                  description="No pending seller applications require review."
                />
              ) : (
                pendingSellers.map((s) => (
                  <div key={s.id} className="flex items-center justify-between rounded-md border border-border p-3">
                    <div>
                      <p className="font-medium">{s.storeName}</p>
                      <p className="font-mono text-xs text-muted-foreground">{s.supportEmail}</p>
                    </div>
                    <StatusBadge status={s.status} />
                  </div>
                ))
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="flex flex-row items-center justify-between">
              <CardTitle>Recent Platform Orders</CardTitle>
              <Link to="/admin/orders" className={buttonVariants({ variant: "outline", size: "sm" })}>
                <Package className="h-3.5 w-3.5" />
                Order Monitor
              </Link>
            </CardHeader>
            <CardContent className="space-y-2 text-sm">
              {ordersQuery.isLoading ? (
                <TableSkeleton rows={3} />
              ) : orders.length === 0 ? (
                <EmptyState
                  icon={<Package className="h-5 w-5" />}
                  title="No platform orders yet"
                  description="Customer checkouts will surface here with Saga states and correlation IDs."
                />
              ) : (
                orders.slice(0, 5).map((o) => (
                  <div key={o.id} className="flex items-center justify-between rounded-md border border-border p-3">
                    <div>
                      <p className="font-mono text-xs font-semibold">{o.orderNumber}</p>
                      <p className="font-mono text-[11px] text-muted-foreground">Corr: {o.correlationId || "—"}</p>
                    </div>
                    <div className="flex items-center gap-2">
                      <StatusBadge status={o.status} />
                      <span className="font-mono text-xs font-semibold tabular-nums">
                        {formatMoney(o.totalAmount, o.currency)}
                      </span>
                    </div>
                  </div>
                ))
              )}
            </CardContent>
          </Card>
        </div>
      </div>
    </AdminPortalLayout>
  );
}
