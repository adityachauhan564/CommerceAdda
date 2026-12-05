import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import App from "./App";
import { authApi, catalogApi, cartApi, notificationApi, orderApi, userApi } from "./services/api";

describe("Auth, Protected Routes & Customer Flows", () => {
  beforeEach(() => {
    window.localStorage.clear();
    vi.restoreAllMocks();
    vi.spyOn(catalogApi, "listCategories").mockResolvedValue([]);
    vi.spyOn(catalogApi, "listProducts").mockResolvedValue({
      content: [],
      number: 0,
      size: 8,
      totalElements: 0,
      totalPages: 0,
    });
  });

  it("redirects unauthenticated user from /cart to /login and validates email/password", async () => {
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={["/cart"]}>
          <App />
        </MemoryRouter>
      </QueryClientProvider>
    );

    expect(screen.getByRole("heading", { name: /Sign in to CommerceAdda/i })).toBeInTheDocument();

    const submitBtn = screen
      .getAllByRole("button", { name: /^Sign In$/i })
      .find((el) => el.getAttribute("type") === "submit")!;
    fireEvent.click(submitBtn);
    await waitFor(() => {
      expect(screen.getByText("Enter a valid email address")).toBeInTheDocument();
      expect(screen.getByText("Password is required")).toBeInTheDocument();
    });
  });

  it("blocks CUSTOMER from /admin/dashboard and lets CUSTOMER check out idempotently", async () => {
    vi.spyOn(authApi, "refresh").mockResolvedValue({
      accessToken: "jwt-test-token",
      tokenType: "Bearer",
      expiresInSeconds: 900,
      user: {
        id: "user-1",
        email: "alice@commerceadda.dev",
        fullName: "Alice Buyer",
        roles: ["CUSTOMER"],
        sellerId: null,
      },
    });
    vi.spyOn(notificationApi, "getUnreadCount").mockResolvedValue({ unreadCount: 2 });
    vi.spyOn(cartApi, "getCart").mockResolvedValue({
      cartId: "cart-1",
      userId: "user-1",
      currency: "INR",
      totalItems: 1,
      totalQuantity: 2,
      grandTotal: 2000,
      sellerGroups: [
        {
          sellerId: "seller-aaaa1111",
          subtotal: 2000,
          items: [
            {
              productId: "prod-1",
              sellerId: "seller-aaaa1111",
              sku: "KB-01",
              title: "Mechanical Keyboard",
              slug: "mechanical-keyboard",
              unitPrice: 1000,
              currency: "INR",
              quantity: 2,
              availableQty: 10,
              inStock: true,
              availableForCheckout: true,
              lineTotal: 2000,
            },
          ],
        },
      ],
      items: [
        {
          productId: "prod-1",
          sellerId: "seller-aaaa1111",
          sku: "KB-01",
          title: "Mechanical Keyboard",
          slug: "mechanical-keyboard",
          unitPrice: 1000,
          currency: "INR",
          quantity: 2,
          availableQty: 10,
          inStock: true,
          availableForCheckout: true,
          lineTotal: 2000,
        },
      ],
      updatedAt: "2026-12-05T10:00:00Z",
    });
    vi.spyOn(userApi, "listAddresses").mockResolvedValue([
      {
        id: "addr-1",
        label: "Home",
        recipientName: "Alice Buyer",
        phone: "+919876543210",
        line1: "42 MG Road",
        city: "Bengaluru",
        state: "KA",
        postalCode: "560001",
        country: "India",
        isDefault: true,
      },
    ]);
    const checkoutSpy = vi.spyOn(orderApi, "checkout").mockResolvedValue({
      id: "ord-123",
      orderNumber: "CA-2026-0001",
      userId: "user-1",
      status: "CONFIRMED",
      currency: "INR",
      subtotalAmount: 2000,
      taxAmount: 360,
      shippingAmount: 0,
      totalAmount: 2360,
      shippingAddress: {
        label: "Home",
        recipientName: "Alice Buyer",
        phone: "+919876543210",
        line1: "42 MG Road",
        city: "Bengaluru",
        state: "KA",
        postalCode: "560001",
        country: "India",
      },
      paymentMethod: "CARD",
      sellerSubOrders: [],
      statusHistory: [],
      createdAt: "2026-12-05T10:00:00Z",
      updatedAt: "2026-12-05T10:00:00Z",
    });
    vi.spyOn(orderApi, "getMyOrder").mockResolvedValue({
      id: "ord-123",
      orderNumber: "CA-2026-0001",
      userId: "user-1",
      status: "CONFIRMED",
      currency: "INR",
      subtotalAmount: 2000,
      taxAmount: 360,
      shippingAmount: 0,
      totalAmount: 2360,
      shippingAddress: {
        label: "Home",
        recipientName: "Alice Buyer",
        phone: "+919876543210",
        line1: "42 MG Road",
        city: "Bengaluru",
        state: "KA",
        postalCode: "560001",
        country: "India",
      },
      paymentMethod: "CARD",
      sellerSubOrders: [],
      statusHistory: [],
      createdAt: "2026-12-05T10:00:00Z",
      updatedAt: "2026-12-05T10:00:00Z",
    });

    window.localStorage.setItem("commerceadda_has_session", "1");

    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={["/admin/dashboard"]}>
          <App />
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByText("Access Restricted")).toBeInTheDocument();
    });

    const queryClientCart = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const { unmount: unmountCart } = render(
      <QueryClientProvider client={queryClientCart}>
        <MemoryRouter initialEntries={["/cart"]}>
          <App />
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByText(/Seller Subtotal/i)).toBeInTheDocument();
      expect(screen.getByAltText("Mechanical Keyboard")).toBeInTheDocument();
    });
    unmountCart();

    const queryClient2 = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={queryClient2}>
        <MemoryRouter initialEntries={["/checkout"]}>
          <App />
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByText(/2\. Seller-Wise Sub-Orders \(1\)/i)).toBeInTheDocument();
      expect(screen.getByRole("button", { name: /Place Order/i })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole("radio", { name: /UPI Instant Pay/i }));
    fireEvent.click(screen.getByRole("button", { name: /Place Order/i }));
    await waitFor(() => {
      expect(checkoutSpy).toHaveBeenCalledTimes(1);
      expect(checkoutSpy.mock.calls[0][0]).toEqual({
        shippingAddressId: "addr-1",
        paymentMethod: "UPI",
      });
      expect(checkoutSpy.mock.calls[0][1]).toBeTruthy();
      expect(screen.getByText("CA-2026-0001")).toBeInTheDocument();
    });
  });
});
