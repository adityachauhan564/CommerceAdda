import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Bell, CheckCheck } from "lucide-react";
import { useEffect, useState } from "react";
import { EmptyState, ErrorAlert, TableSkeleton } from "@/components/common/AsyncState";
import { PaginationBar } from "@/components/common/PaginationBar";
import { StatusBadge } from "@/components/common/StatusBadge";
import { StorefrontLayout } from "@/components/layout/StorefrontLayout";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { useToast } from "@/contexts/ToastContext";
import { toApiError } from "@/lib/errors";
import { formatDateTime, pageNumberOf } from "@/lib/format";
import { notificationApi } from "@/services/api";

export function NotificationsPage() {
  const queryClient = useQueryClient();
  const { toast } = useToast();
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [page, setPage] = useState(0);

  const listQuery = useQuery({
    queryKey: ["notifications", "me", unreadOnly, page],
    queryFn: () => notificationApi.listMyNotifications(unreadOnly, page, 15),
  });

  const prefQuery = useQuery({
    queryKey: ["notifications", "preferences"],
    queryFn: notificationApi.getPreferences,
  });

  const [prefs, setPrefs] = useState({
    inAppEnabled: true,
    emailEnabled: true,
    orderUpdatesEnabled: true,
    paymentUpdatesEnabled: true,
    marketingEnabled: false,
    overrideEmail: "",
  });

  useEffect(() => {
    if (prefQuery.data) {
      setPrefs({
        inAppEnabled: prefQuery.data.inAppEnabled,
        emailEnabled: prefQuery.data.emailEnabled,
        orderUpdatesEnabled: prefQuery.data.orderUpdatesEnabled,
        paymentUpdatesEnabled: prefQuery.data.paymentUpdatesEnabled,
        marketingEnabled: prefQuery.data.marketingEnabled,
        overrideEmail: prefQuery.data.overrideEmail ?? "",
      });
    }
  }, [prefQuery.data]);

  const markReadMutation = useMutation({
    mutationFn: notificationApi.markRead,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["notifications"] });
    },
  });

  const markAllMutation = useMutation({
    mutationFn: notificationApi.markAllRead,
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ["notifications"] });
      toast({ title: `Marked ${res.updatedCount} notification(s) as read`, variant: "info" });
    },
  });

  const savePrefsMutation = useMutation({
    mutationFn: () =>
      notificationApi.updatePreferences({
        ...prefs,
        overrideEmail: prefs.overrideEmail.trim() || null,
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["notifications", "preferences"] });
      toast({ title: "Preferences saved", variant: "success" });
    },
    onError: (err) => toast({ title: "Save failed", description: toApiError(err).message, variant: "error" }),
  });

  return (
    <StorefrontLayout>
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <div className="space-y-4 lg:col-span-2">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <h1 className="text-2xl font-bold tracking-tight">Notifications</h1>
              <p className="text-xs text-muted-foreground">In-app order & payment alerts from Kafka consumers</p>
            </div>
            <div className="flex items-center gap-2">
              <Button
                variant={unreadOnly ? "default" : "outline"}
                size="sm"
                onClick={() => {
                  setUnreadOnly((v) => !v);
                  setPage(0);
                }}
              >
                Unread Only
              </Button>
              <Button variant="outline" size="sm" onClick={() => markAllMutation.mutate()}>
                <CheckCheck className="h-3.5 w-3.5" />
                Mark All Read
              </Button>
            </div>
          </div>

          {listQuery.isLoading ? (
            <TableSkeleton rows={4} />
          ) : listQuery.isError ? (
            <ErrorAlert error={listQuery.error} onRetry={() => listQuery.refetch()} />
          ) : (listQuery.data?.content ?? []).length === 0 ? (
            <EmptyState
              icon={<Bell className="h-6 w-6" />}
              title="No notifications"
              description={unreadOnly ? "You have zero unread alerts." : "Order confirmations and payment events appear here."}
            />
          ) : (
            <>
              <div className="space-y-2.5">
                {listQuery.data!.content.map((item) => (
                  <Card key={item.id} className={item.read ? "opacity-80" : "border-primary/40"}>
                    <CardContent className="flex flex-wrap items-start justify-between gap-3 p-4">
                      <div className="space-y-1">
                        <div className="flex items-center gap-2">
                          <span className="font-semibold text-sm">{item.title}</span>
                          <StatusBadge status={item.category} label={item.category} />
                          {!item.read && <span className="h-2 w-2 rounded-full bg-primary" />}
                        </div>
                        <p className="text-xs text-muted-foreground">{item.message}</p>
                        <p className="font-mono text-[11px] text-muted-foreground">
                          {formatDateTime(item.createdAt)} · Corr: {item.correlationId || "—"}
                        </p>
                      </div>
                      {!item.read && (
                        <Button
                          variant="outline"
                          size="sm"
                          onClick={() => markReadMutation.mutate(item.id)}
                        >
                          Mark Read
                        </Button>
                      )}
                    </CardContent>
                  </Card>
                ))}
              </div>
              <PaginationBar
                page={pageNumberOf(listQuery.data)}
                totalPages={listQuery.data!.totalPages}
                totalElements={listQuery.data!.totalElements}
                onPageChange={setPage}
              />
            </>
          )}
        </div>

        {/* Preferences */}
        <Card className="h-fit">
          <CardHeader>
            <CardTitle>Preferences</CardTitle>
            <CardDescription>Control delivery channels and alert categories</CardDescription>
          </CardHeader>
          <CardContent className="space-y-3 text-sm">
            {[
              { key: "inAppEnabled", label: "In-app alerts" },
              { key: "emailEnabled", label: "Email alerts" },
              { key: "orderUpdatesEnabled", label: "Order updates" },
              { key: "paymentUpdatesEnabled", label: "Payment alerts" },
              { key: "marketingEnabled", label: "Promotions & marketing" },
            ].map((toggle) => (
              <label key={toggle.key} className="flex items-center justify-between gap-2">
                <span>{toggle.label}</span>
                <input
                  type="checkbox"
                  checked={prefs[toggle.key as keyof typeof prefs] as boolean}
                  onChange={(e) => setPrefs((p) => ({ ...p, [toggle.key]: e.target.checked }))}
                />
              </label>
            ))}

            <div className="space-y-1.5 pt-2">
              <Label htmlFor="pref-email">Override Email (optional)</Label>
              <Input
                id="pref-email"
                type="email"
                value={prefs.overrideEmail}
                onChange={(e) => setPrefs((p) => ({ ...p, overrideEmail: e.target.value }))}
                placeholder="alerts@example.com"
              />
            </div>

            <Button className="w-full" onClick={() => savePrefsMutation.mutate()} disabled={savePrefsMutation.isPending}>
              {savePrefsMutation.isPending ? "Saving..." : "Save Preferences"}
            </Button>
          </CardContent>
        </Card>
      </div>
    </StorefrontLayout>
  );
}
