import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { History, Plus, SlidersHorizontal } from "lucide-react";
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
import { formatDateTime, pageNumberOf } from "@/lib/format";
import { catalogApi, inventoryApi } from "@/services/api";
import type { InventoryAvailabilityResponse } from "@/types/api";

export function SellerInventoryPage() {
  const queryClient = useQueryClient();
  const { toast } = useToast();
  const [page, setPage] = useState(0);
  const [initOpen, setInitOpen] = useState(false);
  const [initProductId, setInitProductId] = useState("");
  const [initQty, setInitQty] = useState("10");

  const [adjustTarget, setAdjustTarget] = useState<InventoryAvailabilityResponse | null>(null);
  const [delta, setDelta] = useState("5");
  const [reason, setReason] = useState("Manual warehouse replenishment");
  const [movementsTarget, setMovementsTarget] = useState<InventoryAvailabilityResponse | null>(null);

  const inventoryQuery = useQuery({
    queryKey: ["seller", "inventory", page],
    queryFn: () => inventoryApi.listSellerInventory(page, 20),
  });

  const productsQuery = useQuery({
    queryKey: ["seller", "products", "all"],
    queryFn: () => catalogApi.listSellerProducts({ page: 0, size: 100 }),
  });

  const movementsQuery = useQuery({
    queryKey: ["seller", "inventory", "movements", movementsTarget?.productId],
    queryFn: () => inventoryApi.listMovements(movementsTarget!.productId, 0, 20),
    enabled: Boolean(movementsTarget),
  });

  const initMutation = useMutation({
    mutationFn: () => {
      const selected = (productsQuery.data?.content ?? []).find((p) => p.id === initProductId);
      if (!selected) {
        throw new Error("Please select a product");
      }
      return inventoryApi.initializeStock(selected.id, selected.sku, Math.max(0, Number(initQty)));
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["seller", "inventory"] });
      setInitOpen(false);
      toast({ title: "SKU stock initialized", variant: "success" });
    },
    onError: (err) => toast({ title: "Init failed", description: toApiError(err).message, variant: "error" }),
  });

  const adjustMutation = useMutation({
    mutationFn: () => inventoryApi.adjustStock(adjustTarget!.productId, Number(delta), reason.trim()),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["seller", "inventory"] });
      setAdjustTarget(null);
      toast({ title: "Stock adjusted", variant: "success" });
    },
    onError: (err) => toast({ title: "Adjustment failed", description: toApiError(err).message, variant: "error" }),
  });

  return (
    <SellerPortalLayout>
      <div className="space-y-5">
        <PageHeader
          title="Seller Inventory"
          description="Manage SKU availability, active order reservations, and stock movement ledgers."
          actions={
            <Button onClick={() => setInitOpen(true)}>
              <Plus className="h-4 w-4" />
              Initialize SKU Stock
            </Button>
          }
        />

        {inventoryQuery.isLoading ? (
          <TableSkeleton rows={5} />
        ) : inventoryQuery.isError ? (
          <ErrorAlert error={inventoryQuery.error} onRetry={() => inventoryQuery.refetch()} />
        ) : (inventoryQuery.data?.content ?? []).length === 0 ? (
          <EmptyState
            title="No inventory SKUs initialized"
            description="Initialize stock for one of your catalog products to enable storefront purchases."
            action={<Button onClick={() => setInitOpen(true)}>Initialize SKU</Button>}
          />
        ) : (
          <>
            <TableWrapper>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>SKU</TableHead>
                    <TableHead>Available</TableHead>
                    <TableHead>Reserved</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead className="text-right">Actions</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {inventoryQuery.data!.content.map((item) => (
                    <TableRow key={item.productId}>
                      <TableCell className="font-mono text-xs font-semibold">{item.sku}</TableCell>
                      <TableCell className="font-mono tabular-nums">{item.availableQty}</TableCell>
                      <TableCell className="font-mono tabular-nums text-muted-foreground">{item.reservedQty}</TableCell>
                      <TableCell>
                        <StatusBadge
                          status={item.availableQty <= 0 ? "OUT_OF_STOCK" : item.availableQty <= 5 ? "LOW_STOCK" : "IN_STOCK"}
                        />
                      </TableCell>
                      <TableCell className="text-right space-x-2">
                        <Button variant="outline" size="sm" onClick={() => setAdjustTarget(item)}>
                          <SlidersHorizontal className="h-3.5 w-3.5" />
                          Adjust
                        </Button>
                        <Button variant="ghost" size="sm" onClick={() => setMovementsTarget(item)}>
                          <History className="h-3.5 w-3.5" />
                          Ledger
                        </Button>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableWrapper>
            <PaginationBar
              page={pageNumberOf(inventoryQuery.data)}
              totalPages={inventoryQuery.data!.totalPages}
              totalElements={inventoryQuery.data!.totalElements}
              onPageChange={setPage}
            />
          </>
        )}
      </div>

      <Dialog open={initOpen} onClose={() => setInitOpen(false)} title="Initialize SKU Inventory">
        <div className="space-y-4">
          <div>
            <Label htmlFor="inv-prod">Product</Label>
            <Select id="inv-prod" value={initProductId} onChange={(e) => setInitProductId(e.target.value)}>
              <option value="">Select product...</option>
              {(productsQuery.data?.content ?? []).map((p) => (
                <option key={p.id} value={p.id}>
                  {p.sku} — {p.title}
                </option>
              ))}
            </Select>
          </div>
          <div>
            <Label htmlFor="inv-qty">Opening Quantity</Label>
            <Input id="inv-qty" type="number" min={0} value={initQty} onChange={(e) => setInitQty(e.target.value)} />
          </div>
          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={() => setInitOpen(false)}>Cancel</Button>
            <Button disabled={!initProductId || initMutation.isPending} onClick={() => initMutation.mutate()}>
              {initMutation.isPending ? "Saving..." : "Initialize"}
            </Button>
          </div>
        </div>
      </Dialog>

      <Dialog
        open={Boolean(adjustTarget)}
        onClose={() => setAdjustTarget(null)}
        title={`Adjust Stock · ${adjustTarget?.sku ?? ""}`}
      >
        <div className="space-y-4">
          <div>
            <Label htmlFor="adj-delta">Quantity Delta (e.g. +10 or -2)</Label>
            <Input id="adj-delta" type="number" value={delta} onChange={(e) => setDelta(e.target.value)} />
          </div>
          <div>
            <Label htmlFor="adj-reason">Audit Reason</Label>
            <Input id="adj-reason" value={reason} onChange={(e) => setReason(e.target.value)} />
          </div>
          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={() => setAdjustTarget(null)}>Cancel</Button>
            <Button disabled={adjustMutation.isPending || !reason.trim()} onClick={() => adjustMutation.mutate()}>
              {adjustMutation.isPending ? "Applying..." : "Apply Adjustment"}
            </Button>
          </div>
        </div>
      </Dialog>

      <Dialog
        open={Boolean(movementsTarget)}
        onClose={() => setMovementsTarget(null)}
        title={`Stock Movements · ${movementsTarget?.sku ?? ""}`}
        maxWidthClass="max-w-2xl"
      >
        {movementsQuery.isLoading ? (
          <TableSkeleton rows={3} />
        ) : (movementsQuery.data?.content ?? []).length === 0 ? (
          <EmptyState
            title="No stock movements recorded"
            description="Adjustments and order reservations will appear chronologically in this ledger."
          />
        ) : (
          <TableWrapper>
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Type</TableHead>
                  <TableHead>Delta</TableHead>
                  <TableHead>Reason</TableHead>
                  <TableHead>When</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {(movementsQuery.data?.content ?? []).map((m) => (
                  <TableRow key={m.id}>
                    <TableCell className="font-mono text-xs">{m.movementType}</TableCell>
                    <TableCell className="font-mono tabular-nums">{m.quantityDelta}</TableCell>
                    <TableCell className="text-xs">{m.reason}</TableCell>
                    <TableCell className="text-xs text-muted-foreground">{formatDateTime(m.createdAt)}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </TableWrapper>
        )}
      </Dialog>
    </SellerPortalLayout>
  );
}
