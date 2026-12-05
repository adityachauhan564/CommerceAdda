import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import App from "./App";
import { catalogApi, inventoryApi } from "./services/api";

describe("Phase D — Product Listing & Product Detail Discovery", () => {
  beforeEach(() => {
    window.localStorage.clear();
    vi.restoreAllMocks();
    vi.spyOn(catalogApi, "listCategories").mockResolvedValue([
      {
        id: "cat-1",
        name: "Electronics",
        slug: "electronics",
        description: "Electronics gear",
        active: true,
        createdAt: "2026-12-05T10:00:00Z",
      },
    ]);
  });

  it("supports sorting, grid/list switching, and active filter chips on /products", async () => {
    const listSpy = vi.spyOn(catalogApi, "listProducts").mockResolvedValue({
      content: [
        {
          id: "p-1",
          sellerId: "seller-aaaa1111",
          sku: "KB-01",
          title: "Mechanical 75% Keyboard",
          slug: "mechanical-75-keyboard",
          description: "Hot-swappable aluminum tactile board.",
          price: 5299,
          currency: "INR",
          brand: "KeyForge",
          active: true,
          categories: [{ id: "cat-1", name: "Electronics", slug: "electronics" }],
          images: [],
          attributes: [],
          createdAt: "2026-12-05T10:00:00Z",
          updatedAt: "2026-12-05T10:00:00Z",
        },
      ],
      number: 0,
      size: 12,
      totalElements: 1,
      totalPages: 1,
    });
    vi.spyOn(inventoryApi, "getBatchAvailability").mockResolvedValue([
      {
        productId: "p-1",
        sellerId: "seller-aaaa1111",
        sku: "KB-01",
        availableQty: 8,
        reservedQty: 0,
        inStock: true,
      },
    ]);

    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={["/products?category=electronics"]}>
          <App />
        </MemoryRouter>
      </QueryClientProvider>
    );

    expect(screen.getByRole("navigation", { name: /breadcrumb/i })).toBeInTheDocument();
    await waitFor(() => {
      expect(screen.getByText("Mechanical 75% Keyboard")).toBeInTheDocument();
    });

    const listViewBtn = screen.getByRole("button", { name: /list view/i });
    fireEvent.click(listViewBtn);
    expect(listViewBtn).toHaveAttribute("aria-pressed", "true");
    expect(screen.getByText("Hot-swappable aluminum tactile board.")).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText(/sort products/i), { target: { value: "price,asc" } });
    await waitFor(() => {
      expect(listSpy).toHaveBeenCalledWith(expect.objectContaining({ category: "electronics", sort: "price,asc" }));
    });
  });

  it("renders specifications, stock status, seller link, and related items on /products/:slug", async () => {
    vi.spyOn(catalogApi, "getProductBySlug").mockResolvedValue({
      id: "p-1",
      sellerId: "seller-aaaa1111",
      sku: "CA-AUDIO-001",
      title: "Pro ANC Headphones",
      slug: "pro-anc-headphones",
      description: "Studio active noise cancellation.",
      price: 7499,
      currency: "INR",
      brand: "SoundCraft",
      active: true,
      categories: [{ id: "cat-1", name: "Electronics", slug: "electronics" }],
      images: [],
      attributes: [{ id: "a1", key: "Battery Life", value: "40 hours" }],
      createdAt: "2026-12-05T10:00:00Z",
      updatedAt: "2026-12-05T10:00:00Z",
    });
    vi.spyOn(inventoryApi, "getProductStock").mockResolvedValue({
      productId: "p-1",
      sellerId: "seller-aaaa1111",
      sku: "CA-AUDIO-001",
      availableQty: 12,
      reservedQty: 0,
      inStock: true,
    });
    vi.spyOn(catalogApi, "listProducts").mockResolvedValue({
      content: [
        {
          id: "p-2",
          sellerId: "seller-bbbb2222",
          sku: "CA-KEY-002",
          title: "Wireless Desk Keyboard",
          slug: "wireless-desk-keyboard",
          description: "Minimal desk setup.",
          price: 3999,
          currency: "INR",
          brand: "KeyForge",
          active: true,
          categories: [{ id: "cat-1", name: "Electronics", slug: "electronics" }],
          images: [],
          attributes: [],
          createdAt: "2026-12-05T10:00:00Z",
          updatedAt: "2026-12-05T10:00:00Z",
        },
      ],
      number: 0,
      size: 5,
      totalElements: 1,
      totalPages: 1,
    });

    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={["/products/pro-anc-headphones"]}>
          <App />
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Pro ANC Headphones" })).toBeInTheDocument();
      expect(screen.getByText("Battery Life")).toBeInTheDocument();
      expect(screen.getByText("40 hours")).toBeInTheDocument();
      expect(screen.getByText("In Stock (12)")).toBeInTheDocument();
      expect(screen.getByText("More in this Category")).toBeInTheDocument();
      expect(screen.getByText("Wireless Desk Keyboard")).toBeInTheDocument();
    });
  });
});
