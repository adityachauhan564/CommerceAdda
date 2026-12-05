import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Pencil, Plus } from "lucide-react";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { z } from "zod";
import { EmptyState, ErrorAlert, TableSkeleton } from "@/components/common/AsyncState";
import { PageHeader } from "@/components/common/PageHeader";
import { PaginationBar } from "@/components/common/PaginationBar";
import { ProductImage } from "@/components/common/ProductImage";
import { StatusBadge } from "@/components/common/StatusBadge";
import { SellerPortalLayout } from "@/components/layout/PortalLayouts";
import { Button } from "@/components/ui/button";
import { AlertDialog, Dialog } from "@/components/ui/dialog";
import { Input, Textarea } from "@/components/ui/input";
import { Label, Select } from "@/components/ui/label";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow, TableWrapper } from "@/components/ui/table";
import { useToast } from "@/contexts/ToastContext";
import { toApiError } from "@/lib/errors";
import { formatMoney, pageNumberOf, slugify } from "@/lib/format";
import { catalogApi, type ProductUpsertPayload } from "@/services/api";
import type { ProductResponse } from "@/types/api";

const productSchema = z.object({
  sku: z.string().regex(/^[A-Za-z0-9_-]+$/, "Letters, numbers, underscores, and hyphens only").min(2),
  title: z.string().min(2, "Title is required").max(200),
  slug: z.string().regex(/^[a-z0-9-]+$/, "Lowercase slug required").min(3),
  description: z.string().min(5, "Description required"),
  price: z.number({ message: "Valid price required" }).min(0.01, "Price must be positive"),
  brand: z.string().optional(),
  categoryId: z.string().optional(),
  imageUrl: z.string().optional(),
});

type ProductFormValues = z.infer<typeof productSchema>;

export function SellerProductsPage() {
  const queryClient = useQueryClient();
  const { toast } = useToast();
  const [page, setPage] = useState(0);
  const [q, setQ] = useState("");
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<ProductResponse | null>(null);
  const [toggleTarget, setToggleTarget] = useState<ProductResponse | null>(null);

  const productsQuery = useQuery({
    queryKey: ["seller", "products", q, page],
    queryFn: () => catalogApi.listSellerProducts({ q: q || undefined, page, size: 15 }),
  });

  const categoriesQuery = useQuery({
    queryKey: ["catalog", "categories"],
    queryFn: catalogApi.listCategories,
  });

  const form = useForm<ProductFormValues>({
    resolver: zodResolver(productSchema),
  });

  const openCreate = () => {
    setEditing(null);
    form.reset({ sku: "", title: "", slug: "", description: "", price: 0, brand: "", categoryId: "", imageUrl: "" });
    setModalOpen(true);
  };

  const openEdit = (p: ProductResponse) => {
    setEditing(p);
    form.reset({
      sku: p.sku,
      title: p.title,
      slug: p.slug,
      description: p.description,
      price: Number(p.price),
      brand: p.brand ?? "",
      categoryId: p.categories?.[0]?.id ?? "",
      imageUrl: p.images?.[0]?.url ?? "",
    });
    setModalOpen(true);
  };

  const saveMutation = useMutation({
    mutationFn: (values: ProductFormValues) => {
      const payload: ProductUpsertPayload = {
        sku: values.sku.trim(),
        title: values.title.trim(),
        slug: values.slug.trim(),
        description: values.description.trim(),
        price: values.price,
        currency: "INR",
        brand: values.brand?.trim() || undefined,
        active: editing ? editing.active : true,
        categoryIds: values.categoryId ? [values.categoryId] : [],
        images: values.imageUrl?.trim()
          ? [{ url: values.imageUrl.trim(), altText: values.title.trim(), displayOrder: 0, primary: true }]
          : [],
      };
      return editing ? catalogApi.updateSellerProduct(editing.id, payload) : catalogApi.createSellerProduct(payload);
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["seller", "products"] });
      setModalOpen(false);
      toast({ title: editing ? "Product updated" : "Product created", variant: "success" });
    },
    onError: (err) => toast({ title: "Save failed", description: toApiError(err).message, variant: "error" }),
  });

  const toggleMutation = useMutation({
    mutationFn: (p: ProductResponse) => catalogApi.toggleSellerProduct(p.id, !p.active),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["seller", "products"] });
      setToggleTarget(null);
      toast({ title: "Product status updated", variant: "info" });
    },
  });

  return (
    <SellerPortalLayout>
      <div className="space-y-5">
        <PageHeader
          title="Seller Products"
          description="Create listings, manage pricing, and toggle storefront visibility."
          actions={
            <div className="flex flex-wrap items-center gap-2">
              <Input
                value={q}
                onChange={(e) => {
                  setQ(e.target.value);
                  setPage(0);
                }}
                placeholder="Search SKU or title..."
                className="w-48"
              />
              <Button onClick={openCreate}>
                <Plus className="h-4 w-4" />
                New Product
              </Button>
            </div>
          }
        />

        {productsQuery.isLoading ? (
          <TableSkeleton rows={5} />
        ) : productsQuery.isError ? (
          <ErrorAlert error={productsQuery.error} onRetry={() => productsQuery.refetch()} />
        ) : (productsQuery.data?.content ?? []).length === 0 ? (
          <EmptyState
            title="No seller products yet"
            description="Create your first product listing and initialize stock in Inventory."
            action={<Button onClick={openCreate}>Create Product</Button>}
          />
        ) : (
          <>
            <TableWrapper>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>SKU</TableHead>
                    <TableHead>Title</TableHead>
                    <TableHead>Price</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead className="text-right">Actions</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {productsQuery.data!.content.map((p) => (
                    <TableRow key={p.id}>
                      <TableCell className="font-mono text-xs">{p.sku}</TableCell>
                      <TableCell>
                        <div className="flex items-center gap-2.5">
                          <div className="h-9 w-9 shrink-0 overflow-hidden rounded border border-border bg-muted">
                            <ProductImage src={p.images?.[0]?.url} alt={p.title} hint={p.sku} lazy={false} />
                          </div>
                          <span className="font-medium text-sm">{p.title}</span>
                        </div>
                      </TableCell>
                      <TableCell className="font-mono tabular-nums">{formatMoney(p.price, p.currency)}</TableCell>
                      <TableCell>
                        <StatusBadge status={p.active ? "ACTIVE" : "INACTIVE"} />
                      </TableCell>
                      <TableCell className="text-right space-x-2">
                        <Button variant="outline" size="sm" onClick={() => openEdit(p)}>
                          <Pencil className="h-3.5 w-3.5" />
                          Edit
                        </Button>
                        <Button
                          variant={p.active ? "destructive" : "secondary"}
                          size="sm"
                          onClick={() => setToggleTarget(p)}
                        >
                          {p.active ? "Deactivate" : "Activate"}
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

      <Dialog open={modalOpen} onClose={() => setModalOpen(false)} title={editing ? "Edit Product" : "New Product"}>
        <form onSubmit={form.handleSubmit((v) => saveMutation.mutate(v))} className="space-y-3">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div>
              <Label htmlFor="sp-sku">SKU</Label>
              <Input id="sp-sku" {...form.register("sku")} />
              {form.formState.errors.sku && <p className="text-xs text-destructive">{form.formState.errors.sku.message}</p>}
            </div>
            <div>
              <Label htmlFor="sp-price">Price (INR)</Label>
              <Input id="sp-price" type="number" step="0.01" {...form.register("price", { valueAsNumber: true })} />
            </div>
          </div>
          <div>
            <Label htmlFor="sp-title">Title</Label>
            <Input
              id="sp-title"
              {...form.register("title", {
                onChange: (e) => {
                  if (!editing && !form.getFieldState("slug").isDirty) {
                    form.setValue("slug", slugify(e.target.value));
                  }
                },
              })}
            />
          </div>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div>
              <Label htmlFor="sp-slug">Slug</Label>
              <Input id="sp-slug" {...form.register("slug")} />
            </div>
            <div>
              <Label htmlFor="sp-brand">Brand</Label>
              <Input id="sp-brand" {...form.register("brand")} />
            </div>
          </div>
          <div>
            <Label htmlFor="sp-cat">Category</Label>
            <Select id="sp-cat" {...form.register("categoryId")}>
              <option value="">None</option>
              {(categoriesQuery.data ?? []).map((c) => (
                <option key={c.id} value={c.id}>{c.name}</option>
              ))}
            </Select>
          </div>
          <div>
            <Label htmlFor="sp-img">Primary Image URL (optional)</Label>
            <Input id="sp-img" {...form.register("imageUrl")} placeholder="https://..." />
          </div>
          <div>
            <Label htmlFor="sp-desc">Description</Label>
            <Textarea id="sp-desc" {...form.register("description")} />
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <Button variant="outline" onClick={() => setModalOpen(false)}>Cancel</Button>
            <Button type="submit" disabled={saveMutation.isPending}>
              {saveMutation.isPending ? "Saving..." : "Save Product"}
            </Button>
          </div>
        </form>
      </Dialog>

      <AlertDialog
        open={Boolean(toggleTarget)}
        onClose={() => setToggleTarget(null)}
        onConfirm={() => toggleTarget && toggleMutation.mutate(toggleTarget)}
        title={toggleTarget?.active ? "Deactivate listing?" : "Activate listing?"}
        description={`Change active state for "${toggleTarget?.title}"?`}
        confirmLabel={toggleTarget?.active ? "Deactivate" : "Activate"}
        destructive={Boolean(toggleTarget?.active)}
        isLoading={toggleMutation.isPending}
      />
    </SellerPortalLayout>
  );
}
