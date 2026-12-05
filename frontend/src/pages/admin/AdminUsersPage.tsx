import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Shield } from "lucide-react";
import { useState } from "react";
import { EmptyState, ErrorAlert, TableSkeleton } from "@/components/common/AsyncState";
import { PageHeader } from "@/components/common/PageHeader";
import { PaginationBar } from "@/components/common/PaginationBar";
import { AdminPortalLayout } from "@/components/layout/PortalLayouts";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Dialog } from "@/components/ui/dialog";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow, TableWrapper } from "@/components/ui/table";
import { useToast } from "@/contexts/ToastContext";
import { toApiError } from "@/lib/errors";
import { formatDateTime, pageNumberOf } from "@/lib/format";
import { userApi } from "@/services/api";
import type { UserProfileResponse, UserRole } from "@/types/api";

const ASSIGNABLE_ROLES: UserRole[] = ["CUSTOMER", "SELLER", "ADMIN", "OPERATIONS"];

export function AdminUsersPage() {
  const queryClient = useQueryClient();
  const { toast } = useToast();
  const [page, setPage] = useState(0);
  const [editing, setEditing] = useState<UserProfileResponse | null>(null);
  const [selectedRoles, setSelectedRoles] = useState<UserRole[]>([]);

  const usersQuery = useQuery({
    queryKey: ["admin", "users", page],
    queryFn: () => userApi.listAdminUsers(page, 20),
  });

  const openRoles = (u: UserProfileResponse) => {
    setEditing(u);
    setSelectedRoles([...u.roles]);
  };

  const toggleRole = (role: UserRole) => {
    setSelectedRoles((prev) =>
      prev.includes(role) ? prev.filter((r) => r !== role) : [...prev, role]
    );
  };

  const updateMutation = useMutation({
    mutationFn: () => userApi.updateUserRoles(editing!.id, selectedRoles),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["admin", "users"] });
      setEditing(null);
      toast({ title: "User roles updated", variant: "success" });
    },
    onError: (err) => toast({ title: "Update failed", description: toApiError(err).message, variant: "error" }),
  });

  return (
    <AdminPortalLayout>
      <div className="space-y-5">
        <PageHeader
          title="User Management"
          description="Assign RBAC roles (`CUSTOMER`, `SELLER`, `ADMIN`, `OPERATIONS`)."
        />

        {usersQuery.isLoading ? (
          <TableSkeleton rows={5} />
        ) : usersQuery.isError ? (
          <ErrorAlert error={usersQuery.error} onRetry={() => usersQuery.refetch()} />
        ) : (usersQuery.data?.content ?? []).length === 0 ? (
          <EmptyState title="No users found" description="Registered users appear here." />
        ) : (
          <>
            <TableWrapper>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>User</TableHead>
                    <TableHead>Email</TableHead>
                    <TableHead>Roles</TableHead>
                    <TableHead>Created</TableHead>
                    <TableHead className="text-right">Action</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {usersQuery.data!.content.map((u) => (
                    <TableRow key={u.id}>
                      <TableCell className="font-medium">{u.fullName}</TableCell>
                      <TableCell className="font-mono text-xs">{u.email}</TableCell>
                      <TableCell className="space-x-1">
                        {u.roles.map((r) => (
                          <Badge key={r} variant="secondary">{r}</Badge>
                        ))}
                      </TableCell>
                      <TableCell className="text-xs text-muted-foreground">{formatDateTime(u.createdAt)}</TableCell>
                      <TableCell className="text-right">
                        <Button variant="outline" size="sm" onClick={() => openRoles(u)}>
                          <Shield className="h-3.5 w-3.5" />
                          Roles
                        </Button>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableWrapper>
            <PaginationBar
              page={pageNumberOf(usersQuery.data)}
              totalPages={usersQuery.data!.totalPages}
              totalElements={usersQuery.data!.totalElements}
              onPageChange={setPage}
            />
          </>
        )}
      </div>

      <Dialog open={Boolean(editing)} onClose={() => setEditing(null)} title={`Edit Roles · ${editing?.email ?? ""}`}>
        <div className="space-y-4">
          <div className="space-y-2">
            {ASSIGNABLE_ROLES.map((role) => (
              <label key={role} className="flex items-center gap-2 text-sm">
                <input
                  type="checkbox"
                  checked={selectedRoles.includes(role)}
                  onChange={() => toggleRole(role)}
                />
                <span className="font-mono">{role}</span>
              </label>
            ))}
          </div>
          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={() => setEditing(null)}>Cancel</Button>
            <Button disabled={selectedRoles.length === 0 || updateMutation.isPending} onClick={() => updateMutation.mutate()}>
              {updateMutation.isPending ? "Saving..." : "Save Roles"}
            </Button>
          </div>
        </div>
      </Dialog>
    </AdminPortalLayout>
  );
}
