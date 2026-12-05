import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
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
import { formatDateTime, pageNumberOf } from "@/lib/format";
import { userApi } from "@/services/api";
import type { SellerResponse, SellerStatus } from "@/types/api";

export function AdminSellersPage() {
  const queryClient = useQueryClient();
  const { toast } = useToast();
  const [statusFilter, setStatusFilter] = useState<SellerStatus | "">("PENDING_APPROVAL");
  const [page, setPage] = useState(0);
  const [approveTarget, setApproveTarget] = useState<SellerResponse | null>(null);
  const [rejectTarget, setRejectTarget] = useState<{ seller: SellerResponse; status: "REJECTED" | "SUSPENDED" } | null>(null);
  const [reason, setReason] = useState("");

  const sellersQuery = useQuery({
    queryKey: ["admin", "sellers", statusFilter, page],
    queryFn: () => userApi.listAdminSellers(statusFilter, page, 20),
  });

  const statusMutation = useMutation({
    mutationFn: ({ id, status, rejectionReason }: { id: string; status: SellerStatus; rejectionReason?: string }) =>
      userApi.updateSellerStatus(id, status, rejectionReason),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["admin", "sellers"] });
      setApproveTarget(null);
      setRejectTarget(null);
      setReason("");
      toast({ title: "Seller status updated", variant: "success" });
    },
    onError: (err) => toast({ title: "Action failed", description: toApiError(err).message, variant: "error" }),
  });

  return (
    <AdminPortalLayout>
      <div className="space-y-5">
        <PageHeader
          title="Seller Approvals & Moderation"
          description="Approve applications to grant SELLER privileges or suspend stores."
          actions={
            <Select
              aria-label="Filter sellers"
              value={statusFilter}
              onChange={(e) => {
                setStatusFilter(e.target.value as SellerStatus | "");
                setPage(0);
              }}
              className="w-48"
            >
              <option value="">All Sellers</option>
              <option value="PENDING_APPROVAL">PENDING_APPROVAL</option>
              <option value="APPROVED">APPROVED</option>
              <option value="REJECTED">REJECTED</option>
              <option value="SUSPENDED">SUSPENDED</option>
            </Select>
          }
        />

        {sellersQuery.isLoading ? (
          <TableSkeleton rows={4} />
        ) : sellersQuery.isError ? (
          <ErrorAlert error={sellersQuery.error} onRetry={() => sellersQuery.refetch()} />
        ) : (sellersQuery.data?.content ?? []).length === 0 ? (
          <EmptyState title="No sellers matching filter" description="Switch status filter to inspect other sellers." />
        ) : (
          <>
            <TableWrapper>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Store</TableHead>
                    <TableHead>Support Email</TableHead>
                    <TableHead>Applied</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead className="text-right">Actions</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {sellersQuery.data!.content.map((s) => (
                    <TableRow key={s.id}>
                      <TableCell>
                        <p className="font-medium">{s.storeName}</p>
                        <p className="font-mono text-xs text-muted-foreground">{s.storeSlug}</p>
                      </TableCell>
                      <TableCell className="font-mono text-xs">{s.supportEmail}</TableCell>
                      <TableCell className="text-xs text-muted-foreground">{formatDateTime(s.createdAt)}</TableCell>
                      <TableCell>
                        <StatusBadge status={s.status} />
                      </TableCell>
                      <TableCell className="text-right space-x-2">
                        {s.status !== "APPROVED" && (
                          <Button size="sm" onClick={() => setApproveTarget(s)}>
                            Approve
                          </Button>
                        )}
                        {s.status === "PENDING_APPROVAL" && (
                          <Button variant="destructive" size="sm" onClick={() => setRejectTarget({ seller: s, status: "REJECTED" })}>
                            Reject
                          </Button>
                        )}
                        {s.status === "APPROVED" && (
                          <Button variant="destructive" size="sm" onClick={() => setRejectTarget({ seller: s, status: "SUSPENDED" })}>
                            Suspend
                          </Button>
                        )}
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableWrapper>
            <PaginationBar
              page={pageNumberOf(sellersQuery.data)}
              totalPages={sellersQuery.data!.totalPages}
              totalElements={sellersQuery.data!.totalElements}
              onPageChange={setPage}
            />
          </>
        )}
      </div>

      <AlertDialog
        open={Boolean(approveTarget)}
        onClose={() => setApproveTarget(null)}
        onConfirm={() => approveTarget && statusMutation.mutate({ id: approveTarget.id, status: "APPROVED" })}
        title={`Approve "${approveTarget?.storeName}"?`}
        description="Grants SELLER role and revokes existing refresh tokens so permissions refresh cleanly."
        confirmLabel="Approve Seller"
        destructive={false}
        isLoading={statusMutation.isPending}
      />

      <Dialog
        open={Boolean(rejectTarget)}
        onClose={() => setRejectTarget(null)}
        title={`${rejectTarget?.status === "SUSPENDED" ? "Suspend" : "Reject"} "${rejectTarget?.seller.storeName ?? ""}"`}
      >
        <div className="space-y-4">
          <div>
            <Label htmlFor="rej-reason">Reason</Label>
            <Input id="rej-reason" value={reason} onChange={(e) => setReason(e.target.value)} placeholder="Incomplete verification..." />
          </div>
          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={() => setRejectTarget(null)}>Cancel</Button>
            <Button
              variant="destructive"
              disabled={statusMutation.isPending}
              onClick={() =>
                rejectTarget &&
                statusMutation.mutate({
                  id: rejectTarget.seller.id,
                  status: rejectTarget.status,
                  rejectionReason: reason.trim() || undefined,
                })
              }
            >
              {rejectTarget?.status === "SUSPENDED" ? "Suspend Store" : "Reject Application"}
            </Button>
          </div>
        </div>
      </Dialog>
    </AdminPortalLayout>
  );
}
