import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { EmptyState, ErrorAlert, TableSkeleton } from "@/components/common/AsyncState";
import { PageHeader } from "@/components/common/PageHeader";
import { PaginationBar } from "@/components/common/PaginationBar";
import { StatusBadge } from "@/components/common/StatusBadge";
import { AdminPortalLayout } from "@/components/layout/PortalLayouts";
import { Button } from "@/components/ui/button";
import { AlertDialog } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow, TableWrapper } from "@/components/ui/table";
import { useToast } from "@/contexts/ToastContext";
import { formatMoney, pageNumberOf, shortId } from "@/lib/format";
import { catalogApi } from "@/services/api";
import type { ProductResponse } from "@/types/api";

export function AdminProductsPage() {
  const queryClient = useQueryClient();
  const { toast } = useToast();
  const [q, setQ] = useState("");
  const [page, setPage] = useState(0);
  const [target, setTarget] = useState<ProductResponse | null>(null);

  const productsQuery = useQuery({
    queryKey: ["admin", "products", q, page],
    queryFn: () => catalogApi.listAdminProducts({ q: q || undefined, page, size: 20 }),
  });

  const statusMutation = useMutation({
    mutationFn: (p: ProductResponse) => catalogApi.updateAdminProductStatus(p.id, !p.active),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["admin", "products"] });
      setTarget(null);
      toast({ title: "Catalog moderation status updated", variant: "success" });
    },
  });

  return (
    <AdminPortalLayout>
      <div className="space-y-5">
        <PageHeader
          title="Product Oversight"
          description="Cross-seller catalog moderation and listing deactivation controls."
          actions={
            <Input
              value={q}
              onChange={(e) => {
                setQ(e.target.value);
                setPage(0);
              }}
              placeholder="Filter by title or SKU..."
              className="w-56"
            />
          }
        />

        {productsQuery.isLoading ? (
          <TableSkeleton rows={5} />
        ) : productsQuery.isError ? (
          <ErrorAlert error={productsQuery.error} onRetry={() => productsQuery.refetch()} />
        ) : (productsQuery.data?.content ?? []).length === 0 ? (
          <EmptyState title="No products found" description="Try another search query." />
        ) : (
          <>
            <TableWrapper>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>SKU</TableHead>
                    <TableHead>Title</TableHead>
                    <TableHead>Seller</TableHead>
                    <TableHead>Price</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead className="text-right">Action</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {productsQuery.data!.content.map((p) => (
                    <TableRow key={p.id}>
                      <TableCell className="font-mono text-xs">{p.sku}</TableCell>
                      <TableCell className="font-medium text-sm">{p.title}</TableCell>
                      <TableCell className="font-mono text-xs">{shortId(p.sellerId)}</TableCell>
                      <TableCell className="font-mono tabular-nums">{formatMoney(p.price, p.currency)}</TableCell>
                      <TableCell>
                        <StatusBadge status={p.active ? "ACTIVE" : "INACTIVE"} />
                      </TableCell>
                      <TableCell className="text-right">
                        <Button
                          variant={p.active ? "destructive" : "outline"}
                          size="sm"
                          onClick={() => setTarget(p)}
                        >
                          {p.active ? "Deactivate" : "Restore"}
                        </Button>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableWrapper>
            <PaginationBar
              page={pageNumberOf(productsQuery.data)}
              totalPages={productsQuery.data!.totalPages}
              totalElements={productsQuery.data!.totalElements}
              onPageChange={setPage}
            />
          </>
        )}
      </div>

      <AlertDialog
        open={Boolean(target)}
        onClose={() => setTarget(null)}
        onConfirm={() => target && statusMutation.mutate(target)}
        title={target?.active ? "Moderate & deactivate product?" : "Restore product listing?"}
        description={`Confirm status change for "${target?.title}" (${target?.sku}).`}
        confirmLabel={target?.active ? "Deactivate" : "Restore"}
        destructive={Boolean(target?.active)}
        isLoading={statusMutation.isPending}
      />
    </AdminPortalLayout>
  );
}
