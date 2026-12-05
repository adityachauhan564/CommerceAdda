import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { RefreshCw, RotateCcw } from "lucide-react";
import { useState } from "react";
import { EmptyState, ErrorAlert, TableSkeleton } from "@/components/common/AsyncState";
import { PageHeader } from "@/components/common/PageHeader";
import { PaginationBar } from "@/components/common/PaginationBar";
import { StatusBadge } from "@/components/common/StatusBadge";
import { AdminPortalLayout } from "@/components/layout/PortalLayouts";
import { Button } from "@/components/ui/button";
import { AlertDialog, Dialog } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label, Select } from "@/components/ui/label";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow, TableWrapper } from "@/components/ui/table";
import { useToast } from "@/contexts/ToastContext";
import { toApiError } from "@/lib/errors";
import { formatDateTime, formatMoney, pageNumberOf, shortId } from "@/lib/format";
import { paymentApi } from "@/services/api";
import type { PaymentResponse, PaymentStatus } from "@/types/api";

export function AdminPaymentsPage() {
  const queryClient = useQueryClient();
  const { toast } = useToast();
  const [statusFilter, setStatusFilter] = useState<PaymentStatus | "">("");
  const [page, setPage] = useState(0);

  const [reconcileTarget, setReconcileTarget] = useState<PaymentResponse | null>(null);
  const [outcome, setOutcome] = useState<PaymentStatus>("SUCCEEDED");
  const [reason, setReason] = useState("Verified against provider ledger");
  const [refundTarget, setRefundTarget] = useState<PaymentResponse | null>(null);

  const paymentsQuery = useQuery({
    queryKey: ["admin", "payments", statusFilter, page],
    queryFn: () => paymentApi.listAdminPayments(statusFilter, page, 20),
  });

  const reconcileMutation = useMutation({
    mutationFn: () => paymentApi.reconcilePayment(reconcileTarget!.paymentId, outcome, reason),
    onSuccess: (updated) => {
      queryClient.invalidateQueries({ queryKey: ["admin", "payments"] });
      setReconcileTarget(null);
      toast({ title: `Payment reconciled -> ${updated.status}`, variant: "success" });
    },
    onError: (err) => toast({ title: "Reconcile failed", description: toApiError(err).message, variant: "error" }),
  });

  const refundMutation = useMutation({
    mutationFn: (id: string) => paymentApi.refundPayment(id, "Admin refund issued from console"),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["admin", "payments"] });
      setRefundTarget(null);
      toast({ title: "Payment refunded", variant: "success" });
    },
    onError: (err) => toast({ title: "Refund failed", description: toApiError(err).message, variant: "error" }),
  });

  return (
    <AdminPortalLayout>
      <div className="space-y-5">
        <PageHeader
          title="Payment Monitoring"
          description="Track payment attempts, resolve UNKNOWN provider timeouts, and issue refunds."
          actions={
            <Select
              aria-label="Filter payments"
              value={statusFilter}
              onChange={(e) => {
                setStatusFilter(e.target.value as PaymentStatus | "");
                setPage(0);
              }}
              className="w-44"
            >
              <option value="">All Payments</option>
              <option value="UNKNOWN">UNKNOWN</option>
              <option value="FAILED">FAILED</option>
              <option value="SUCCEEDED">SUCCEEDED</option>
              <option value="REFUNDED">REFUNDED</option>
            </Select>
          }
        />

        {paymentsQuery.isLoading ? (
          <TableSkeleton rows={5} />
        ) : paymentsQuery.isError ? (
          <ErrorAlert error={paymentsQuery.error} onRetry={() => paymentsQuery.refetch()} />
        ) : (paymentsQuery.data?.content ?? []).length === 0 ? (
          <EmptyState title="No payments found" description="Adjust filter or wait for checkouts." />
        ) : (
          <>
            <TableWrapper>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Order ID</TableHead>
                    <TableHead>Method</TableHead>
                    <TableHead>Attempts</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead>Amount</TableHead>
                    <TableHead>Updated</TableHead>
                    <TableHead className="text-right">Action</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {paymentsQuery.data!.content.map((p) => (
                    <TableRow key={p.paymentId}>
                      <TableCell className="font-mono text-xs">{shortId(p.orderId)}</TableCell>
                      <TableCell className="font-mono text-xs">{p.paymentMethod}</TableCell>
                      <TableCell className="font-mono text-xs tabular-nums">{p.attempts?.length ?? 0}</TableCell>
                      <TableCell>
                        <StatusBadge status={p.status} />
                      </TableCell>
                      <TableCell className="font-mono tabular-nums">{formatMoney(p.amount, p.currency)}</TableCell>
                      <TableCell className="text-xs text-muted-foreground">{formatDateTime(p.updatedAt)}</TableCell>
                      <TableCell className="text-right space-x-2">
                        {p.status === "UNKNOWN" && (
                          <Button variant="outline" size="sm" onClick={() => setReconcileTarget(p)}>
                            <RefreshCw className="h-3.5 w-3.5" />
                            Reconcile
                          </Button>
                        )}
                        {p.status === "SUCCEEDED" && (
                          <Button variant="destructive" size="sm" onClick={() => setRefundTarget(p)}>
                            <RotateCcw className="h-3.5 w-3.5" />
                            Refund
                          </Button>
                        )}
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableWrapper>
            <PaginationBar
              page={pageNumberOf(paymentsQuery.data)}
              totalPages={paymentsQuery.data!.totalPages}
              totalElements={paymentsQuery.data!.totalElements}
              onPageChange={setPage}
            />
          </>
        )}
      </div>

      <Dialog
        open={Boolean(reconcileTarget)}
        onClose={() => setReconcileTarget(null)}
        title={`Reconcile Payment · ${shortId(reconcileTarget?.orderId)}`}
      >
        <div className="space-y-4">
          <div>
            <Label htmlFor="rec-out">Resolved Outcome</Label>
            <Select id="rec-out" value={outcome} onChange={(e) => setOutcome(e.target.value as PaymentStatus)}>
              <option value="SUCCEEDED">SUCCEEDED</option>
              <option value="FAILED">FAILED</option>
            </Select>
          </div>
          <div>
            <Label htmlFor="rec-reason">Audit Note</Label>
            <Input id="rec-reason" value={reason} onChange={(e) => setReason(e.target.value)} />
          </div>
          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={() => setReconcileTarget(null)}>Cancel</Button>
            <Button disabled={reconcileMutation.isPending} onClick={() => reconcileMutation.mutate()}>
              {reconcileMutation.isPending ? "Submitting..." : "Apply Outcome"}
            </Button>
          </div>
        </div>
      </Dialog>

      <AlertDialog
        open={Boolean(refundTarget)}
        onClose={() => setRefundTarget(null)}
        onConfirm={() => refundTarget && refundMutation.mutate(refundTarget.paymentId)}
        title="Issue full payment refund?"
        description={`Refund ${formatMoney(refundTarget?.amount, refundTarget?.currency)} and emit payment.refunded outbox event?`}
        confirmLabel="Refund Payment"
        isLoading={refundMutation.isPending}
      />
    </AdminPortalLayout>
  );
}
