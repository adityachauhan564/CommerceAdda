import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import App from "./App";
import { authApi, catalogApi, inventoryApi, notificationApi, orderApi, paymentApi, userApi } from "./services/api";

describe("Phase F — Seller & Admin Operational Dashboards", () => {
  beforeEach(() => {
    window.localStorage.clear();
    vi.restoreAllMocks();
    window.localStorage.setItem("commerceadda_has_session", "1");
    vi.spyOn(notificationApi, "getUnreadCount").mockResolvedValue({ unreadCount: 0 });
  });

  it("renders SellerDashboardPage metrics and empty sub-order state cleanly", async () => {
    vi.spyOn(authApi, "refresh").mockResolvedValue({
      accessToken: "jwt-seller",
      tokenType: "Bearer",
      expiresInSeconds: 900,
      user: {
        id: "u-seller",
        email: "seller@commerceadda.dev",
        fullName: "Ravi Crafts",
        roles: ["SELLER", "CUSTOMER"],
        sellerId: "seller-1",
      },
    });
    vi.spyOn(catalogApi, "listSellerProducts").mockResolvedValue({
      content: [],
      number: 0,
      size: 50,
      totalElements: 3,
      totalPages: 1,
    });
    vi.spyOn(inventoryApi, "listSellerInventory").mockResolvedValue({
      content: [
        {
          productId: "p1",
          sellerId: "seller-1",
          sku: "CA-01",
          availableQty: 2,
          reservedQty: 0,
          inStock: true,
        },
      ],
      number: 0,
      size: 50,
      totalElements: 1,
      totalPages: 1,
    });
    vi.spyOn(orderApi, "listSellerSubOrders").mockResolvedValue({
      content: [],
      number: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
    });

    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={["/seller/dashboard"]}>
          <App />
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Seller Overview" })).toBeInTheDocument();
      expect(screen.getByText("Catalog Listings")).toBeInTheDocument();
      expect(screen.getByText("No sub-orders yet")).toBeInTheDocument();
    });
  });

  it("renders AdminDashboardPage KPI metrics and seller onboarding queue", async () => {
    vi.spyOn(authApi, "refresh").mockResolvedValue({
      accessToken: "jwt-admin",
      tokenType: "Bearer",
      expiresInSeconds: 900,
      user: {
        id: "u-admin",
        email: "ops@commerceadda.dev",
        fullName: "Platform Admin",
        roles: ["ADMIN", "OPERATIONS"],
        sellerId: null,
      },
    });
    vi.spyOn(orderApi, "listAdminOrders").mockResolvedValue({
      content: [],
      number: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
    });
    vi.spyOn(userApi, "listAdminSellers").mockResolvedValue({
      content: [
        {
          id: "s-pending",
          userId: "u-p",
          storeName: "Artisan Tea House",
          storeSlug: "artisan-tea-house",
          supportEmail: "hello@artisantea.dev",
          status: "PENDING_APPROVAL",
          createdAt: "2026-12-05T10:00:00Z",
        },
      ],
      number: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
    });
    vi.spyOn(paymentApi, "listAdminPayments").mockResolvedValue({
      content: [],
      number: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
    });

    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={["/admin/dashboard"]}>
          <App />
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Platform Overview" })).toBeInTheDocument();
      expect(screen.getByText("Artisan Tea House")).toBeInTheDocument();
      expect(screen.getByText("No platform orders yet")).toBeInTheDocument();
    });
  });
});
