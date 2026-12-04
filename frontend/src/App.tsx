import { Route, Routes } from "react-router-dom";

function HomePlaceholder() {
  return (
    <main className="flex min-h-screen flex-col items-center justify-center bg-background p-6 text-foreground">
      <div className="max-w-lg rounded-lg border border-border bg-card p-8 text-center shadow-sm">
        <h1 className="text-3xl font-bold tracking-tight">CommerceAdda</h1>
        <p className="mt-3 text-sm text-muted-foreground">
          Multi-vendor e-commerce platform skeleton initialized. Storefront, Seller, and Admin portals will be wired in Phase 11.
        </p>
      </div>
    </main>
  );
}

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<HomePlaceholder />} />
    </Routes>
  );
}
