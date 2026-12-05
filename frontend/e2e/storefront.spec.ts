import { expect, test } from "@playwright/test";

test.describe("CommerceAdda E2E Storefront & Discovery", () => {
  test("defaults to Light mode, toggles Dark mode, and dismisses announcement banner", async ({ page }) => {
    const pageErrors: string[] = [];
    page.on("pageerror", (err) => pageErrors.push(err.message));

    await page.goto("/");
    await expect(page.getByRole("heading", { name: /Discover Products\./i })).toBeVisible();

    // Default theme must be Light when storage is clean
    const isDarkInitially = await page.evaluate(() => document.documentElement.classList.contains("dark"));
    expect(isDarkInitially).toBe(false);

    // Toggle Dark mode
    await page.getByRole("button", { name: /Switch to dark mode/i }).click();
    await expect(page.locator("html")).toHaveClass(/dark/);

    // Dismiss announcement bar
    const dismissBanner = page.getByRole("button", { name: /Dismiss announcement/i });
    await expect(dismissBanner).toBeVisible();
    await dismissBanner.click();
    await expect(dismissBanner).toBeHidden();

    // Verify all rendered images load properly
    const brokenImages = await page.evaluate(() =>
      Array.from(document.querySelectorAll("img")).filter((img) => !img.complete || img.naturalWidth === 0).length
    );
    expect(brokenImages).toBe(0);
    expect(pageErrors).toEqual([]);
  });

  test("supports catalog sorting, list view, product detail navigation, and protected route redirect", async ({ page }) => {
    await page.goto("/products");
    await expect(page.getByRole("heading", { name: /Product Catalog/i })).toBeVisible();

    // Sort Low to High and confirm first item is lowest priced seed product
    await page.getByLabel("Sort products").selectOption("price,asc");
    await expect(page).toHaveURL(/sort=price(%2C|,)asc/);
    await expect(page.locator("main")).toContainText("Weatherproof Commuter Laptop Backpack");

    // Toggle List view
    await page.getByRole("button", { name: /List view/i }).click();
    await expect(page.getByRole("button", { name: /List view/i })).toHaveAttribute("aria-pressed", "true");

    // Navigate into product detail page
    await page.getByRole("link", { name: /Weatherproof Commuter Laptop Backpack/i }).first().click();
    await expect(page.getByRole("heading", { name: /Weatherproof Commuter Laptop Backpack/i })).toBeVisible();
    await expect(page.getByRole("heading", { name: "Specifications" })).toBeVisible();
    await expect(page.getByRole("button", { name: /Add to Cart/i })).toBeVisible();

    // Protected route redirects anonymous users cleanly to /login
    await page.goto("/cart");
    await expect(page).toHaveURL(/\/login/);
    await expect(page.getByRole("heading", { name: /Sign In/i })).toBeVisible();
  });

  test("maintains zero horizontal overflow and usable navigation drawer on 375px mobile", async ({ page }) => {
    await page.setViewportSize({ width: 375, height: 812 });
    await page.goto("/");

    const hasHorizontalOverflow = await page.evaluate(
      () => document.documentElement.scrollWidth > window.innerWidth
    );
    expect(hasHorizontalOverflow).toBe(false);

    await page.getByRole("button", { name: /Open navigation menu/i }).click();
    const drawer = page.getByRole("dialog");
    await expect(drawer).toBeVisible();
    await expect(drawer.getByRole("link", { name: "All Products" })).toBeVisible();
    await drawer.getByRole("button", { name: /Close/i }).click();
    await expect(drawer).toBeHidden();
  });
});
