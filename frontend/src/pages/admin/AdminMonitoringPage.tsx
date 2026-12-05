import { useQuery } from "@tanstack/react-query";
import { Activity, ExternalLink } from "lucide-react";
import { useState } from "react";
import { EmptyState, ErrorAlert, TableSkeleton } from "@/components/common/AsyncState";
import { PageHeader } from "@/components/common/PageHeader";
import { PaginationBar } from "@/components/common/PaginationBar";
import { StatusBadge } from "@/components/common/StatusBadge";
import { AdminPortalLayout } from "@/components/layout/PortalLayouts";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Select } from "@/components/ui/label";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow, TableWrapper } from "@/components/ui/table";
import { formatDateTime, pageNumberOf } from "@/lib/format";
import { monitoringApi, notificationApi } from "@/services/api";
import type { NotificationChannel, NotificationStatus } from "@/types/api";

export function AdminMonitoringPage() {
  const [channel, setChannel] = useState<NotificationChannel | "">("");
  const [status, setStatus] = useState<NotificationStatus | "">("");
  const [page, setPage] = useState(0);

  const healthQuery = useQuery({
    queryKey: ["monitoring", "gateway-health"],
    queryFn: monitoringApi.checkGatewayHealth,
    retry: false,
  });

  const auditQuery = useQuery({
    queryKey: ["admin", "notifications", channel, status, page],
    queryFn: () => notificationApi.listAdminNotifications({ channel, status, page, size: 15 }),
  });

  return (
    <AdminPortalLayout>
      <div className="space-y-6">
        <PageHeader
          title="System Monitoring & Notification Audit"
          description="Gateway health, observability portals, and asynchronous Kafka notification logs."
        />

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
          <Card>
            <CardContent className="p-5">
              <div className="flex items-center justify-between text-xs text-muted-foreground">
                <span>API Gateway Health</span>
                <Activity className="h-4 w-4 text-primary" />
              </div>
              <div className="mt-2">
                <StatusBadge
                  status={healthQuery.data?.status === "UP" ? "ACTIVE" : healthQuery.isError ? "FAILED" : "PENDING"}
                  label={healthQuery.data?.status ?? (healthQuery.isError ? "UNREACHABLE" : "CHECKING")}
                />
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardContent className="flex items-center justify-between p-5">
              <div>
                <p className="text-xs text-muted-foreground">Prometheus Metrics</p>
                <p className="mt-1 font-mono text-sm font-medium">localhost:9090</p>
              </div>
              <a
                href="http://localhost:9090"
                target="_blank"
                rel="noreferrer"
                className="inline-flex items-center gap-1 text-xs font-medium text-primary hover:underline"
              >
                Open <ExternalLink className="h-3.5 w-3.5" />
              </a>
            </CardContent>
          </Card>

          <Card>
            <CardContent className="flex items-center justify-between p-5">
              <div>
                <p className="text-xs text-muted-foreground">Grafana Dashboards</p>
                <p className="mt-1 font-mono text-sm font-medium">localhost:3001</p>
              </div>
              <a
                href="http://localhost:3001"
                target="_blank"
                rel="noreferrer"
                className="inline-flex items-center gap-1 text-xs font-medium text-primary hover:underline"
              >
                Open <ExternalLink className="h-3.5 w-3.5" />
              </a>
            </CardContent>
          </Card>
        </div>

        <Card>
          <CardHeader className="flex flex-wrap flex-row items-center justify-between gap-3">
            <CardTitle>Notification Delivery Audit (`IN_APP` & `EMAIL`)</CardTitle>
            <div className="flex gap-2">
              <Select
                aria-label="Filter notification channel"
                value={channel}
                onChange={(e) => {
                  setChannel(e.target.value as NotificationChannel | "");
                  setPage(0);
                }}
                className="w-32"
              >
                <option value="">All Channels</option>
                <option value="IN_APP">IN_APP</option>
                <option value="EMAIL">EMAIL</option>
              </Select>
              <Select
                aria-label="Filter notification status"
                value={status}
                onChange={(e) => {
                  setStatus(e.target.value as NotificationStatus | "");
                  setPage(0);
                }}
                className="w-32"
              >
                <option value="">All Status</option>
                <option value="SENT">SENT</option>
                <option value="FAILED">FAILED</option>
                <option value="SKIPPED">SKIPPED</option>
              </Select>
            </div>
          </CardHeader>
          <CardContent>
            {auditQuery.isLoading ? (
              <TableSkeleton rows={4} />
            ) : auditQuery.isError ? (
              <ErrorAlert error={auditQuery.error} onRetry={() => auditQuery.refetch()} />
            ) : (auditQuery.data?.content ?? []).length === 0 ? (
              <EmptyState
                title="No notification delivery records"
                description="Kafka-triggered IN_APP and EMAIL notifications will appear here once emitted."
              />
            ) : (
              <>
                <TableWrapper>
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>Template</TableHead>
                        <TableHead>Channel</TableHead>
                        <TableHead>Status</TableHead>
                        <TableHead>Correlation ID</TableHead>
                        <TableHead>Created</TableHead>
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {(auditQuery.data?.content ?? []).map((n) => (
                        <TableRow key={n.id}>
                          <TableCell className="font-mono text-xs">{n.template}</TableCell>
                          <TableCell className="font-mono text-xs">{n.channel}</TableCell>
                          <TableCell>
                            <StatusBadge status={n.status} />
                          </TableCell>
                          <TableCell className="font-mono text-xs text-muted-foreground">
                            {n.correlationId || "—"}
                          </TableCell>
                          <TableCell className="text-xs text-muted-foreground">{formatDateTime(n.createdAt)}</TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </TableWrapper>
                {auditQuery.data && (
                  <PaginationBar
                    page={pageNumberOf(auditQuery.data)}
                    totalPages={auditQuery.data.totalPages}
                    totalElements={auditQuery.data.totalElements}
                    onPageChange={setPage}
                  />
                )}
              </>
            )}
          </CardContent>
        </Card>
      </div>
    </AdminPortalLayout>
  );
}
