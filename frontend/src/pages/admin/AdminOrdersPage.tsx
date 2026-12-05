import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { RefreshCw } from "lucide-react";
import { useState } from "react";
import { EmptyState, ErrorAlert, TableSkeleton } from "@/components/common/AsyncState";
import { PageHeader } from "@/components/common/PageHeader";
import { PaginationBar } from "@/components/common/PaginationBar";
import { StatusBadge } from "@/components/common/StatusBadge";
import { AdminPortalLayout } from "@/components/layout/PortalLayouts";
import { Button } from "@/components/ui/button";
import { Select } from "@/components/ui/label";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow, TableWrapper } from "@/components/ui/table";
import { useToast } from "@/contexts/ToastContext";
import { toApiError } from "@/lib/errors";
import { formatDateTime, formatMoney, pageNumberOf } from "@/lib/format";
import { orderApi } from "@/services/api";
import type { OrderStatus } from "@/types/api";

export function AdminOrdersPage() {
  const queryClient = useQueryClient();
  const { toast } = useToast();
  const [statusFilter, setStatusFilter] = useState<OrderStatus | "">("");
  const [page, setPage] = useState(0);

  const ordersQuery = useQuery({
    queryKey: ["admin", "orders", statusFilter, page],
    queryFn: () => orderApi.listAdminOrders(statusFilter, page, 20),
  });

  const reconcileMutation = useMutation({
    mutationFn: (orderId: string) => orderApi.reconcileOrder(orderId),
    onSuccess: (updated) => {
      queryClient.invalidateQueries({ queryKey: ["admin", "orders"] });
      toast({ title: `Reconciled ${updated.orderNumber}`, description: `New state: ${updated.status}`, variant: "success" });
    },
    onError: (err) => toast({ title: "Reconcile failed", description: toApiError(err).message, variant: "error" }),
  });

  return (
    <AdminPortalLayout>
      <div className="space-y-5">
        <PageHeader
          title="Order & Saga Monitoring"
          description="Inspect correlation IDs, Saga recovery state, and reconcile PAYMENT_UNKNOWN orders."
          actions={
            <Select
              aria-label="Filter admin orders"
              value={statusFilter}
              onChange={(e) => {
                setStatusFilter(e.target.value as OrderStatus | "");
                setPage(0);
              }}
              className="w-48"
            >
              <option value="">All Statuses</option>
              <option value="PAYMENT_UNKNOWN">PAYMENT_UNKNOWN</option>
              <option value="COMPENSATING">COMPENSATING</option>
              <option value="PENDING">PENDING</option>
              <option value="CONFIRMED">CONFIRMED</option>
              <option value="CANCELLED">CANCELLED</option>
            </Select>
          }
        />

        {ordersQuery.isLoading ? (
          <TableSkeleton rows={5} />
        ) : ordersQuery.isError ? (
          <ErrorAlert error={ordersQuery.error} onRetry={() => ordersQuery.refetch()} />
        ) : (ordersQuery.data?.content ?? []).length === 0 ? (
          <EmptyState title="No orders matching filter" description="Adjust status filter to view other platform orders." />
        ) : (
          <>
            <TableWrapper>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Order #</TableHead>
                    <TableHead>Saga</TableHead>
                    <TableHead>Correlation ID</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead>Total</TableHead>
                    <TableHead>Updated</TableHead>
                    <TableHead className="text-right">Action</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {ordersQuery.data!.content.map((o) => (
                    <TableRow key={o.id}>
                      <TableCell className="font-mono text-xs font-semibold">{o.orderNumber}</TableCell>
                      <TableCell className="font-mono text-xs">
                        {o.saga ? `${o.saga.currentStep} (${o.saga.status})` : "—"}
                      </TableCell>
                      <TableCell className="font-mono text-xs text-muted-foreground">{o.correlationId || "—"}</TableCell>
                      <TableCell>
                        <StatusBadge status={o.status} />
                      </TableCell>
                      <TableCell className="font-mono tabular-nums">{formatMoney(o.totalAmount, o.currency)}</TableCell>
                      <TableCell className="text-xs text-muted-foreground">{formatDateTime(o.updatedAt)}</TableCell>
                      <TableCell className="text-right">
                        {(o.status === "PAYMENT_UNKNOWN" || o.status === "COMPENSATING") && (
                          <Button
                            variant="outline"
                            size="sm"
                            disabled={reconcileMutation.isPending}
                            onClick={() => reconcileMutation.mutate(o.id)}
                          >
                            <RefreshCw className="h-3.5 w-3.5" />
                            Reconcile
                          </Button>
                        )}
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
    </AdminPortalLayout>
  );
}
