import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { MapPin, Pencil, Plus, Trash2 } from "lucide-react";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { z } from "zod";
import { EmptyState, ErrorAlert, TableSkeleton } from "@/components/common/AsyncState";
import { StorefrontLayout } from "@/components/layout/StorefrontLayout";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent } from "@/components/ui/card";
import { AlertDialog, Dialog } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { useToast } from "@/contexts/ToastContext";
import { toApiError } from "@/lib/errors";
import { userApi } from "@/services/api";
import type { AddressResponse } from "@/types/api";

const addressSchema = z.object({
  label: z.string().min(1, "Label required").max(64),
  recipientName: z.string().min(2, "Recipient required").max(150),
  phone: z.string().min(6, "Phone required").max(30),
  line1: z.string().min(3, "Address line 1 required").max(255),
  line2: z.string().max(255).optional(),
  city: z.string().min(2, "City required").max(100),
  state: z.string().min(2, "State required").max(100),
  postalCode: z.string().min(3, "Postal code required").max(20),
  country: z.string().min(2, "Country required").max(80),
  isDefault: z.boolean(),
});

type AddressValues = z.infer<typeof addressSchema>;

export function AddressesPage() {
  const queryClient = useQueryClient();
  const { toast } = useToast();
  const [editing, setEditing] = useState<AddressResponse | null>(null);
  const [modalOpen, setModalOpen] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState<AddressResponse | null>(null);

  const addressesQuery = useQuery({ queryKey: ["addresses"], queryFn: userApi.listAddresses });

  const form = useForm<AddressValues>({
    resolver: zodResolver(addressSchema),
    defaultValues: { country: "India", isDefault: true, label: "Home" },
  });

  const openCreate = () => {
    setEditing(null);
    form.reset({
      label: "Home",
      recipientName: "",
      phone: "",
      line1: "",
      line2: "",
      city: "",
      state: "",
      postalCode: "",
      country: "India",
      isDefault: true,
    });
    setModalOpen(true);
  };

  const openEdit = (addr: AddressResponse) => {
    setEditing(addr);
    form.reset({
      label: addr.label,
      recipientName: addr.recipientName,
      phone: addr.phone,
      line1: addr.line1,
      line2: addr.line2 ?? "",
      city: addr.city,
      state: addr.state,
      postalCode: addr.postalCode,
      country: addr.country,
      isDefault: addr.isDefault,
    });
    setModalOpen(true);
  };

  const saveMutation = useMutation({
    mutationFn: (values: AddressValues) => {
      const payload = { ...values, line2: values.line2?.trim() || undefined };
      return editing ? userApi.updateAddress(editing.id, payload) : userApi.createAddress(payload);
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["addresses"] });
      setModalOpen(false);
      toast({ title: editing ? "Address updated" : "Address added", variant: "success" });
    },
    onError: (err) => toast({ title: "Save failed", description: toApiError(err).message, variant: "error" }),
  });

  const deleteMutation = useMutation({
    mutationFn: (id: string) => userApi.deleteAddress(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["addresses"] });
      setDeleteTarget(null);
      toast({ title: "Address deleted", variant: "info" });
    },
  });

  return (
    <StorefrontLayout>
      <div className="mx-auto max-w-4xl space-y-5">
        <div className="flex items-center justify-between">
          <div>
            <h1 className="text-2xl font-bold tracking-tight">Saved Addresses</h1>
            <p className="text-xs text-muted-foreground">Manage delivery addresses for fast checkout</p>
          </div>
          <Button onClick={openCreate}>
            <Plus className="h-4 w-4" />
            Add Address
          </Button>
        </div>

        {addressesQuery.isLoading ? (
          <TableSkeleton rows={3} />
        ) : addressesQuery.isError ? (
          <ErrorAlert error={addressesQuery.error} onRetry={() => addressesQuery.refetch()} />
        ) : (addressesQuery.data ?? []).length === 0 ? (
          <EmptyState
            icon={<MapPin className="h-6 w-6" />}
            title="No saved addresses"
            description="Add a shipping address to speed up your multi-seller checkouts."
            action={<Button onClick={openCreate}>Add Shipping Address</Button>}
          />
        ) : (
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            {addressesQuery.data!.map((addr) => (
              <Card key={addr.id}>
                <CardContent className="space-y-2 p-5">
                  <div className="flex items-center justify-between">
                    <span className="font-semibold">{addr.label}</span>
                    {addr.isDefault && <Badge variant="success">Default</Badge>}
                  </div>
                  <p className="text-sm font-medium">{addr.recipientName}</p>
                  <p className="text-xs text-muted-foreground">
                    {addr.line1}
                    {addr.line2 ? `, ${addr.line2}` : ""}, {addr.city}, {addr.state} {addr.postalCode}, {addr.country}
                  </p>
                  <p className="font-mono text-xs text-muted-foreground">{addr.phone}</p>
                  <div className="flex gap-2 pt-2">
                    <Button variant="outline" size="sm" onClick={() => openEdit(addr)}>
                      <Pencil className="h-3.5 w-3.5" />
                      Edit
                    </Button>
                    <Button variant="ghost" size="sm" onClick={() => setDeleteTarget(addr)}>
                      <Trash2 className="h-3.5 w-3.5 text-destructive" />
                      Delete
                    </Button>
                  </div>
                </CardContent>
              </Card>
            ))}
          </div>
        )}
      </div>

      <Dialog
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        title={editing ? "Edit Address" : "Add Address"}
      >
        <form onSubmit={form.handleSubmit((v) => saveMutation.mutate(v))} className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <div>
            <Label htmlFor="addr-label">Label</Label>
            <Input id="addr-label" {...form.register("label")} />
          </div>
          <div>
            <Label htmlFor="addr-rec">Recipient Name</Label>
            <Input id="addr-rec" {...form.register("recipientName")} />
          </div>
          <div>
            <Label htmlFor="addr-phone">Phone</Label>
            <Input id="addr-phone" {...form.register("phone")} />
          </div>
          <div>
            <Label htmlFor="addr-line1">Address Line 1</Label>
            <Input id="addr-line1" {...form.register("line1")} />
          </div>
          <div>
            <Label htmlFor="addr-city">City</Label>
            <Input id="addr-city" {...form.register("city")} />
          </div>
          <div>
            <Label htmlFor="addr-state">State</Label>
            <Input id="addr-state" {...form.register("state")} />
          </div>
          <div>
            <Label htmlFor="addr-zip">Postal Code</Label>
            <Input id="addr-zip" {...form.register("postalCode")} />
          </div>
          <div>
            <Label htmlFor="addr-country">Country</Label>
            <Input id="addr-country" {...form.register("country")} />
          </div>
          <label className="col-span-full flex items-center gap-2 text-sm">
            <input type="checkbox" {...form.register("isDefault")} />
            Set as default delivery address
          </label>
          <div className="col-span-full flex justify-end gap-2 pt-2">
            <Button variant="outline" onClick={() => setModalOpen(false)}>Cancel</Button>
            <Button type="submit" disabled={saveMutation.isPending}>
              {saveMutation.isPending ? "Saving..." : "Save Address"}
            </Button>
          </div>
        </form>
      </Dialog>

      <AlertDialog
        open={Boolean(deleteTarget)}
        onClose={() => setDeleteTarget(null)}
        onConfirm={() => deleteTarget && deleteMutation.mutate(deleteTarget.id)}
        title="Delete address?"
        description={`Remove "${deleteTarget?.label}" from saved addresses?`}
        confirmLabel="Delete"
        isLoading={deleteMutation.isPending}
      />
    </StorefrontLayout>
  );
}
