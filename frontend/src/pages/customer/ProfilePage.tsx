import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Store } from "lucide-react";
import { useEffect } from "react";
import { useForm } from "react-hook-form";
import { Link } from "react-router-dom";
import { z } from "zod";
import { ErrorAlert, TableSkeleton } from "@/components/common/AsyncState";
import { StatusBadge } from "@/components/common/StatusBadge";
import { StorefrontLayout } from "@/components/layout/StorefrontLayout";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { useAuth } from "@/contexts/AuthContext";
import { useToast } from "@/contexts/ToastContext";
import { toApiError } from "@/lib/errors";
import { slugify } from "@/lib/format";
import { userApi } from "@/services/api";

const profileSchema = z.object({
  fullName: z.string().min(2, "Name is required").max(150),
  phone: z.string().max(30).optional(),
});

const sellerSchema = z.object({
  storeName: z.string().min(2, "Store name is required").max(150),
  storeSlug: z.string().regex(/^[a-z0-9-]+$/, "Use lowercase letters, numbers, and hyphens").min(3),
  taxId: z.string().max(64).optional(),
  supportEmail: z.string().email("Valid support email required"),
});

export function ProfilePage() {
  const queryClient = useQueryClient();
  const { toast } = useToast();
  const { hasRole } = useAuth();

  const meQuery = useQuery({ queryKey: ["users", "me"], queryFn: userApi.getMe });
  const sellerQuery = useQuery({
    queryKey: ["sellers", "me"],
    queryFn: userApi.getMySeller,
    retry: false,
  });

  const profileForm = useForm<z.infer<typeof profileSchema>>({
    resolver: zodResolver(profileSchema),
  });

  useEffect(() => {
    if (meQuery.data) {
      profileForm.reset({
        fullName: meQuery.data.fullName,
        phone: meQuery.data.phone ?? "",
      });
    }
  }, [meQuery.data, profileForm]);

  const sellerForm = useForm<z.infer<typeof sellerSchema>>({
    resolver: zodResolver(sellerSchema),
  });

  const updateProfileMutation = useMutation({
    mutationFn: (values: z.infer<typeof profileSchema>) =>
      userApi.updateMe({ fullName: values.fullName.trim(), phone: values.phone?.trim() || undefined }),
    onSuccess: (updated) => {
      queryClient.setQueryData(["users", "me"], updated);
      toast({ title: "Profile updated", variant: "success" });
    },
    onError: (err) => toast({ title: "Update failed", description: toApiError(err).message, variant: "error" }),
  });

  const applySellerMutation = useMutation({
    mutationFn: userApi.applyAsSeller,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["sellers", "me"] });
      toast({ title: "Seller application submitted", description: "Pending admin approval.", variant: "success" });
    },
    onError: (err) => toast({ title: "Application failed", description: toApiError(err).message, variant: "error" }),
  });

  const sellerNotRegistered = sellerQuery.isError && toApiError(sellerQuery.error).status === 404;

  return (
    <StorefrontLayout>
      <div className="mx-auto max-w-4xl space-y-6">
        <div>
          <h1 className="text-2xl font-bold tracking-tight">Account & Seller Onboarding</h1>
          <p className="text-xs text-muted-foreground">Manage your profile, roles, and CommerceAdda store registration</p>
        </div>

        {meQuery.isLoading ? (
          <TableSkeleton rows={4} />
        ) : meQuery.isError ? (
          <ErrorAlert error={meQuery.error} onRetry={() => meQuery.refetch()} />
        ) : (
          <div className="grid grid-cols-1 gap-6 md:grid-cols-2">
            <Card>
              <CardHeader>
                <CardTitle>Profile Details</CardTitle>
                <CardDescription>
                  Signed in as <span className="font-mono">{meQuery.data?.email}</span>
                </CardDescription>
              </CardHeader>
              <CardContent className="space-y-4">
                <div className="flex flex-wrap gap-1.5">
                  {meQuery.data?.roles.map((role) => (
                    <Badge key={role} variant="secondary">
                      {role}
                    </Badge>
                  ))}
                </div>

                <form onSubmit={profileForm.handleSubmit((v) => updateProfileMutation.mutate(v))} className="space-y-3">
                  <div>
                    <Label htmlFor="prof-name">Full Name</Label>
                    <Input id="prof-name" {...profileForm.register("fullName")} />
                    {profileForm.formState.errors.fullName && (
                      <p className="text-xs text-destructive">{profileForm.formState.errors.fullName.message}</p>
                    )}
                  </div>
                  <div>
                    <Label htmlFor="prof-phone">Phone</Label>
                    <Input id="prof-phone" {...profileForm.register("phone")} />
                  </div>
                  <Button type="submit" disabled={updateProfileMutation.isPending}>
                    {updateProfileMutation.isPending ? "Saving..." : "Save Profile"}
                  </Button>
                </form>

                <div className="flex gap-2 border-t border-border pt-3 text-xs">
                  <Link to="/addresses">
                    <Button variant="outline" size="sm">Manage Addresses</Button>
                  </Link>
                  <Link to="/notifications">
                    <Button variant="outline" size="sm">Notification Preferences</Button>
                  </Link>
                </div>
              </CardContent>
            </Card>

            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <Store className="h-4 w-4 text-primary" />
                  Seller Store Status
                </CardTitle>
                <CardDescription>Sell your products directly through CommerceAdda</CardDescription>
              </CardHeader>
              <CardContent>
                {sellerQuery.data ? (
                  <div className="space-y-3 text-sm">
                    <div className="flex items-center justify-between">
                      <span className="font-semibold">{sellerQuery.data.storeName}</span>
                      <StatusBadge status={sellerQuery.data.status} />
                    </div>
                    <p className="font-mono text-xs text-muted-foreground">Slug: {sellerQuery.data.storeSlug}</p>
                    <p className="text-xs text-muted-foreground">Support: {sellerQuery.data.supportEmail}</p>
                    {sellerQuery.data.rejectionReason && (
                      <p className="text-xs text-destructive">Reason: {sellerQuery.data.rejectionReason}</p>
                    )}
                    {hasRole("SELLER") && (
                      <Link to="/seller/dashboard">
                        <Button className="mt-2 w-full">Open Seller Dashboard</Button>
                      </Link>
                    )}
                  </div>
                ) : sellerNotRegistered ? (
                  <form onSubmit={sellerForm.handleSubmit((v) => applySellerMutation.mutate(v))} className="space-y-3">
                    <div>
                      <Label htmlFor="sel-name">Store Name</Label>
                      <Input
                        id="sel-name"
                        {...sellerForm.register("storeName", {
                          onChange: (e) => {
                            if (!sellerForm.getFieldState("storeSlug").isDirty) {
                              sellerForm.setValue("storeSlug", slugify(e.target.value));
                            }
                          },
                        })}
                      />
                      {sellerForm.formState.errors.storeName && (
                        <p className="text-xs text-destructive">{sellerForm.formState.errors.storeName.message}</p>
                      )}
                    </div>
                    <div>
                      <Label htmlFor="sel-slug">Store Slug</Label>
                      <Input id="sel-slug" {...sellerForm.register("storeSlug")} />
                      {sellerForm.formState.errors.storeSlug && (
                        <p className="text-xs text-destructive">{sellerForm.formState.errors.storeSlug.message}</p>
                      )}
                    </div>
                    <div>
                      <Label htmlFor="sel-email">Support Email</Label>
                      <Input id="sel-email" type="email" {...sellerForm.register("supportEmail")} />
                      {sellerForm.formState.errors.supportEmail && (
                        <p className="text-xs text-destructive">{sellerForm.formState.errors.supportEmail.message}</p>
                      )}
                    </div>
                    <div>
                      <Label htmlFor="sel-tax">Tax ID / GSTIN (optional)</Label>
                      <Input id="sel-tax" {...sellerForm.register("taxId")} />
                    </div>
                    <Button type="submit" className="w-full" disabled={applySellerMutation.isPending}>
                      {applySellerMutation.isPending ? "Submitting..." : "Submit Seller Application"}
                    </Button>
                  </form>
                ) : sellerQuery.isError ? (
                  <ErrorAlert error={sellerQuery.error} />
                ) : (
                  <TableSkeleton rows={2} />
                )}
              </CardContent>
            </Card>
          </div>
        )}
      </div>
    </StorefrontLayout>
  );
}
