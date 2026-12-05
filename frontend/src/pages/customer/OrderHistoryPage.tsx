import { useQuery } from "@tanstack/react-query";
import { ArrowRight, Package } from "lucide-react";
import { useState } from "react";
import { Link } from "react-router-dom";
import { EmptyState, ErrorAlert, TableSkeleton } from "@/components/common/AsyncState";
import { PaginationBar } from "@/components/common/PaginationBar";
import { StatusBadge } from "@/components/common/StatusBadge";
import { StorefrontLayout } from "@/components/layout/StorefrontLayout";
import { Button } from "@/components/ui/button";
import { Select } from "@/components/ui/label";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow, TableWrapper } from "@/components/ui/table";
import { formatDateTime, formatMoney, pageNumberOf } from "@/lib/format";
import { orderApi } from "@/services/api";
import type { OrderStatus } from "@/types/api";

export function OrderHistoryPage() {
  const [statusFilter, setStatusFilter] = useState<OrderStatus | "">("");
  const [page, setPage] = useState(0);

  const ordersQuery = useQuery({
    queryKey: ["orders", "me", statusFilter, page],
    queryFn: () => orderApi.listMyOrders(statusFilter, page, 10),
  });

  return (
    <StorefrontLayout>
      <div className="space-y-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h1 className="text-2xl font-bold tracking-tight">My Orders</h1>
            <p className="text-xs text-muted-foreground">Track Saga payment states and per-seller shipments</p>
          </div>
          <Select
            aria-label="Filter orders by status"
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value as OrderStatus | "");
              setPage(0);
            }}
            className="w-48"
          >
            <option value="">All Statuses</option>
            <option value="PENDING">PENDING</option>
            <option value="CONFIRMED">CONFIRMED</option>
            <option value="PAYMENT_UNKNOWN">PAYMENT_UNKNOWN</option>
            <option value="COMPENSATING">COMPENSATING</option>
            <option value="CANCELLED">CANCELLED</option>
          </Select>
        </div>

        {ordersQuery.isLoading ? (
          <TableSkeleton rows={5} />
        ) : ordersQuery.isError ? (
          <ErrorAlert error={ordersQuery.error} onRetry={() => ordersQuery.refetch()} />
        ) : (ordersQuery.data?.content ?? []).length === 0 ? (
          <EmptyState
            icon={<Package className="h-6 w-6" />}
            title="No orders found"
            description="Once you place an order, you can track Saga milestones and seller deliveries here."
            action={
              <Link to="/products">
                <Button>Start Shopping</Button>
              </Link>
            }
          />
        ) : (
          <>
            <TableWrapper>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Order #</TableHead>
                    <TableHead>Placed</TableHead>
                    <TableHead>Sub-Orders</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead>Total</TableHead>
                    <TableHead className="text-right">Action</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {ordersQuery.data!.content.map((order) => (
                    <TableRow key={order.id}>
                      <TableCell className="font-mono text-xs font-semibold">{order.orderNumber}</TableCell>
                      <TableCell className="text-xs text-muted-foreground">{formatDateTime(order.createdAt)}</TableCell>
                      <TableCell className="font-mono text-xs tabular-nums">
                        {order.sellerSubOrders?.length ?? 0}
                      </TableCell>
                      <TableCell>
                        <StatusBadge status={order.status} />
                      </TableCell>
                      <TableCell className="font-mono text-sm font-semibold tabular-nums">
                        {formatMoney(order.totalAmount, order.currency)}
                      </TableCell>
                      <TableCell className="text-right">
                        <Link to={`/orders/${order.id}/tracking`}>
                          <Button variant="outline" size="sm">
                            Track
                            <ArrowRight className="h-3.5 w-3.5" />
                          </Button>
                        </Link>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableWrapper>

            <PaginationBar
              page={pageNumberOf(ordersQuery.data)}
              totalPages={ordersQuery.data!.totalPages}
              totalElements={ordersQuery.data!.totalElements}
              onPageChange={setPage}
            />
          </>
        )}
      </div>
    </StorefrontLayout>
  );
}
