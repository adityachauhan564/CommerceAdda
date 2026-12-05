import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Truck } from "lucide-react";
import { useState } from "react";
import { EmptyState, ErrorAlert, TableSkeleton } from "@/components/common/AsyncState";
import { PageHeader } from "@/components/common/PageHeader";
import { PaginationBar } from "@/components/common/PaginationBar";
import { StatusBadge } from "@/components/common/StatusBadge";
import { SellerPortalLayout } from "@/components/layout/PortalLayouts";
import { Button } from "@/components/ui/button";
import { Dialog } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label, Select } from "@/components/ui/label";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow, TableWrapper } from "@/components/ui/table";
import { useToast } from "@/contexts/ToastContext";
import { toApiError } from "@/lib/errors";
import { formatDateTime, formatMoney, pageNumberOf } from "@/lib/format";
import { orderApi } from "@/services/api";
import type { SellerSubOrderResponse, SubOrderStatus } from "@/types/api";

export function SellerOrdersPage() {
  const queryClient = useQueryClient();
  const { toast } = useToast();
  const [statusFilter, setStatusFilter] = useState<SubOrderStatus | "">("");
  const [page, setPage] = useState(0);

  const [target, setTarget] = useState<SellerSubOrderResponse | null>(null);
  const [nextStatus, setNextStatus] = useState<SubOrderStatus>("PACKING");
  const [trackingNumber, setTrackingNumber] = useState("");
  const [carrier, setCarrier] = useState("");

  const ordersQuery = useQuery({
    queryKey: ["seller", "orders", statusFilter, page],
    queryFn: () => orderApi.listSellerSubOrders(statusFilter, page, 15),
  });

  const openFulfill = (sub: SellerSubOrderResponse) => {
    setTarget(sub);
    const defaultNext: SubOrderStatus =
      sub.status === "CONFIRMED"
        ? "PACKING"
        : sub.status === "PACKING"
        ? "SHIPPED"
        : "DELIVERED";
    setNextStatus(defaultNext);
    setTrackingNumber(sub.trackingNumber ?? "");
    setCarrier(sub.carrier ?? "");
  };

  const updateMutation = useMutation({
    mutationFn: () =>
      orderApi.updateSellerSubOrderStatus(target!.id, {
        status: nextStatus,
        trackingNumber: trackingNumber.trim() || undefined,
        carrier: carrier.trim() || undefined,
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["seller", "orders"] });
      setTarget(null);
      toast({ title: "Fulfillment updated", variant: "success" });
    },
    onError: (err) => toast({ title: "Update failed", description: toApiError(err).message, variant: "error" }),
  });

  return (
    <SellerPortalLayout>
      <div className="space-y-5">
        <PageHeader
          title="Seller Sub-Orders"
          description="Advance confirmed sub-orders through packing, shipping, and delivery."
          actions={
            <Select
              aria-label="Filter sub-orders"
              value={statusFilter}
              onChange={(e) => {
                setStatusFilter(e.target.value as SubOrderStatus | "");
                setPage(0);
              }}
              className="w-44"
            >
              <option value="">All Statuses</option>
              <option value="CONFIRMED">CONFIRMED</option>
              <option value="PACKING">PACKING</option>
              <option value="SHIPPED">SHIPPED</option>
              <option value="DELIVERED">DELIVERED</option>
              <option value="CANCELLED">CANCELLED</option>
            </Select>
          }
        />

        {ordersQuery.isLoading ? (
          <TableSkeleton rows={5} />
        ) : ordersQuery.isError ? (
          <ErrorAlert error={ordersQuery.error} onRetry={() => ordersQuery.refetch()} />
        ) : (ordersQuery.data?.content ?? []).length === 0 ? (
          <EmptyState
            title="No seller sub-orders found"
            description="Confirmed customer checkouts containing your items appear here."
          />
        ) : (
          <>
            <TableWrapper>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Sub-Order #</TableHead>
                    <TableHead>Items</TableHead>
                    <TableHead>Created</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead>Total</TableHead>
                    <TableHead className="text-right">Action</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {ordersQuery.data!.content.map((sub) => (
                    <TableRow key={sub.id}>
                      <TableCell className="font-mono text-xs font-semibold">{sub.subOrderNumber}</TableCell>
                      <TableCell className="font-mono text-xs tabular-nums">{sub.items?.length ?? 0}</TableCell>
                      <TableCell className="text-xs text-muted-foreground">{formatDateTime(sub.createdAt)}</TableCell>
                      <TableCell>
                        <StatusBadge status={sub.status} />
                      </TableCell>
                      <TableCell className="font-mono font-semibold tabular-nums">
                        {formatMoney(sub.totalAmount, sub.currency)}
                      </TableCell>
                      <TableCell className="text-right">
                        {["CONFIRMED", "PACKING", "SHIPPED"].includes(sub.status) && (
                          <Button variant="outline" size="sm" onClick={() => openFulfill(sub)}>
                            <Truck className="h-3.5 w-3.5" />
                            Fulfill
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

      <Dialog
        open={Boolean(target)}
        onClose={() => setTarget(null)}
        title={`Fulfill ${target?.subOrderNumber ?? ""}`}
      >
        <div className="space-y-4">
          <div>
            <Label htmlFor="fulfill-status">Next Status</Label>
            <Select
              id="fulfill-status"
              value={nextStatus}
              onChange={(e) => setNextStatus(e.target.value as SubOrderStatus)}
            >
              <option value="PACKING">PACKING</option>
              <option value="SHIPPED">SHIPPED</option>
              <option value="DELIVERED">DELIVERED</option>
            </Select>
          </div>
          <div>
            <Label htmlFor="fulfill-carrier">Carrier (optional)</Label>
            <Input id="fulfill-carrier" value={carrier} onChange={(e) => setCarrier(e.target.value)} placeholder="BlueDart" />
          </div>
          <div>
            <Label htmlFor="fulfill-track">Tracking Number (optional)</Label>
            <Input id="fulfill-track" value={trackingNumber} onChange={(e) => setTrackingNumber(e.target.value)} />
          </div>
          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={() => setTarget(null)}>Cancel</Button>
            <Button disabled={updateMutation.isPending} onClick={() => updateMutation.mutate()}>
              {updateMutation.isPending ? "Updating..." : "Update Status"}
            </Button>
          </div>
        </div>
      </Dialog>
    </SellerPortalLayout>
  );
}
