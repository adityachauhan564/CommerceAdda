import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import App from "./App";
import { ErrorAlert } from "./components/common/AsyncState";
import { CategoryCard } from "./components/common/CategoryCard";
import { ProductCard } from "./components/common/ProductCard";
import { CollectionPlaceholder } from "./components/storefront/CollectionPlaceholder";
import { ApiError } from "./lib/errors";
import { catalogApi, inventoryApi } from "./services/api";

describe("CommerceAdda Frontend App", () => {
  beforeEach(() => {
    window.localStorage.clear();
    window.sessionStorage.clear();
    document.documentElement.classList.remove("dark");
    vi.restoreAllMocks();
  });

  it("renders redesigned storefront, announcement dismissal, catalog, and dark mode toggle", async () => {
    vi.spyOn(catalogApi, "listCategories").mockResolvedValue([
      {
        id: "cat-1",
        name: "Electronics",
        slug: "electronics",
        description: "Audio & gadgets",
        active: true,
        createdAt: "2026-12-05T10:00:00Z",
      },
    ]);
    vi.spyOn(catalogApi, "listProducts").mockResolvedValue({
      content: [
        {
          id: "prod-1",
          sellerId: "seller-11112222",
          sku: "SONY-WH1000",
          title: "Wireless Noise Cancelling Headphones",
          slug: "wireless-noise-cancelling-headphones",
          description: "Studio audio",
          price: 19999,
          currency: "INR",
          brand: "Sony",
          active: true,
          categories: [{ id: "cat-1", name: "Electronics", slug: "electronics" }],
          images: [],
          attributes: [],
          createdAt: "2026-12-05T10:00:00Z",
          updatedAt: "2026-12-05T10:00:00Z",
        },
      ],
      number: 0,
      size: 8,
      totalElements: 1,
      totalPages: 1,
    });
    vi.spyOn(inventoryApi, "getBatchAvailability").mockResolvedValue([
      {
        productId: "prod-1",
        sellerId: "seller-11112222",
        sku: "SONY-WH1000",
        availableQty: 4,
        reservedQty: 0,
        inStock: true,
      },
    ]);

    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter>
          <App />
        </MemoryRouter>
      </QueryClientProvider>
    );

    expect(screen.getByRole("heading", { name: /Discover Products\. Support Independent Sellers\./i })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /dismiss announcement/i })).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: /dismiss announcement/i }));
    expect(screen.queryByRole("button", { name: /dismiss announcement/i })).not.toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getAllByText("Wireless Noise Cancelling Headphones").length).toBeGreaterThan(0);
      expect(screen.getByText("Low Stock (4)")).toBeInTheDocument();
    });

    const themeBtn = screen.getByRole("button", { name: /switch to dark mode/i });
    fireEvent.click(themeBtn);
    expect(document.documentElement.classList.contains("dark")).toBe(true);
    expect(window.localStorage.getItem("commerceadda_theme")).toBe("dark");
  });

  it("displays RFC 7807 correlationId and triggers Retry on ErrorAlert", () => {
    const onRetry = vi.fn();
    render(
      <ErrorAlert
        error={new ApiError("Service temporarily unavailable", 503, "Service Unavailable", "corr-xyz-999")}
        onRetry={onRetry}
      />
    );
    expect(screen.getByText("Service temporarily unavailable")).toBeInTheDocument();
    expect(screen.getByText(/corr-xyz-999/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: /retry/i }));
    expect(onRetry).toHaveBeenCalledTimes(1);
  });

  it("renders CategoryCard, ProductCard list variant, and hides empty CollectionPlaceholder", () => {
    const sampleProduct = {
      id: "prod-2",
      sellerId: "seller-99990000",
      sku: "KB-75",
      title: "Tactile Mechanical Keyboard",
      slug: "tactile-mechanical-keyboard",
      description: "Hot-swappable aluminum frame.",
      price: 5000,
      currency: "INR",
      brand: "KeyForge",
      active: true,
      categories: [],
      images: [],
      attributes: [],
      createdAt: "2026-12-05T10:00:00Z",
      updatedAt: "2026-12-05T10:00:00Z",
    };

    const { container } = render(
      <MemoryRouter>
        <CategoryCard
          category={{
            id: "c1",
            name: "Audio & Headphones",
            slug: "audio-headphones",
            description: "Studio audio gear",
            active: true,
            createdAt: "2026-12-05T10:00:00Z",
          }}
        />
        <ProductCard product={sampleProduct} variant="list" originalPrice={6250} />
        <CollectionPlaceholder title="Recently Viewed" products={[]} />
      </MemoryRouter>
    );

    expect(screen.getByText("Audio & Headphones")).toBeInTheDocument();
    expect(screen.getByText("Tactile Mechanical Keyboard")).toBeInTheDocument();
    expect(screen.getByText("-20%")).toBeInTheDocument();
    expect(screen.queryByText("Recently Viewed")).not.toBeInTheDocument();
    expect(container.querySelector("img")).toBeInTheDocument();
  });
});
