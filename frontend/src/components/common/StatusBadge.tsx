import { Badge, type BadgeProps } from "@/components/ui/badge";

const STATUS_VARIANTS: Record<string, BadgeProps["variant"]> = {
  CONFIRMED: "success",
  DELIVERED: "success",
  SUCCEEDED: "success",
  APPROVED: "success",
  SENT: "success",
  COMPLETED: "success",
  IN_STOCK: "success",
  ACTIVE: "success",

  PAYMENT_UNKNOWN: "warning",
  PENDING_APPROVAL: "warning",
  PENDING: "warning",
  PROCESSING: "warning",
  PACKING: "warning",
  SHIPPED: "default",
  INVENTORY_RESERVED: "default",
  PAYMENT_PENDING: "default",
  COMPENSATING: "warning",
  LOW_STOCK: "warning",
  SKIPPED: "outline",

  CANCELLED: "destructive",
  FAILED: "destructive",
  REJECTED: "destructive",
  SUSPENDED: "destructive",
  OUT_OF_STOCK: "destructive",
  REFUNDED: "secondary",
  INACTIVE: "outline",
};

export function StatusBadge({ status, label }: { status: string; label?: string }) {
  const variant = STATUS_VARIANTS[status.toUpperCase()] ?? "secondary";
  return <Badge variant={variant}>{label ?? status.replace(/_/g, " ")}</Badge>;
}
