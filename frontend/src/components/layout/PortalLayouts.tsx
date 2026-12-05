import type { ReactNode } from "react";
import {
  Activity,
  BarChart3,
  Boxes,
  CreditCard,
  LayoutDashboard,
  Package,
  ShoppingBag,
  Store,
  Users,
} from "lucide-react";
import { PortalSidebarLayout, type SidebarNavItem } from "./PortalSidebarLayout";

const SELLER_NAV: SidebarNavItem[] = [
  { label: "Dashboard", to: "/seller/dashboard", icon: <LayoutDashboard className="h-4 w-4" /> },
  { label: "Products", to: "/seller/products", icon: <ShoppingBag className="h-4 w-4" /> },
  { label: "Inventory", to: "/seller/inventory", icon: <Boxes className="h-4 w-4" /> },
  { label: "Orders", to: "/seller/orders", icon: <Package className="h-4 w-4" /> },
  { label: "Analytics", to: "/seller/analytics", icon: <BarChart3 className="h-4 w-4" /> },
];

const ADMIN_NAV: SidebarNavItem[] = [
  { label: "Dashboard", to: "/admin/dashboard", icon: <LayoutDashboard className="h-4 w-4" /> },
  { label: "Users", to: "/admin/users", icon: <Users className="h-4 w-4" /> },
  { label: "Sellers", to: "/admin/sellers", icon: <Store className="h-4 w-4" /> },
  { label: "Products", to: "/admin/products", icon: <ShoppingBag className="h-4 w-4" /> },
  { label: "Orders", to: "/admin/orders", icon: <Package className="h-4 w-4" /> },
  { label: "Payments", to: "/admin/payments", icon: <CreditCard className="h-4 w-4" /> },
  { label: "Monitoring", to: "/admin/monitoring", icon: <Activity className="h-4 w-4" /> },
];

export function SellerPortalLayout({ children }: { children: ReactNode }) {
  return (
    <PortalSidebarLayout
      portalTitle="Seller Dashboard"
      portalBadge="SELLER"
      navItems={SELLER_NAV}
      sidebarWidthClass="w-60"
    >
      {children}
    </PortalSidebarLayout>
  );
}

export function AdminPortalLayout({ children }: { children: ReactNode }) {
  return (
    <PortalSidebarLayout
      portalTitle="Admin & Ops Console"
      portalBadge="OPS"
      navItems={ADMIN_NAV}
      sidebarWidthClass="w-64"
    >
      {children}
    </PortalSidebarLayout>
  );
}
