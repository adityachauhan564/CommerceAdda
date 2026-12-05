import { Boxes, Layers, PackageCheck, ShieldCheck } from "lucide-react";

const BENEFITS = [
  {
    icon: ShieldCheck,
    title: "Idempotent Checkout",
    description: "Safe retry-protected order submission via unique checkout keys.",
  },
  {
    icon: Layers,
    title: "Independent Sellers",
    description: "Multi-seller carts automatically split into tracked seller sub-orders.",
  },
  {
    icon: Boxes,
    title: "Live Inventory Checks",
    description: "Real-time SKU stock validation before payment authorization.",
  },
  {
    icon: PackageCheck,
    title: "Saga Order Tracking",
    description: "Step-by-step fulfillment status and correlation ID auditability.",
  },
];

export function TrustBenefitStrip() {
  return (
    <section aria-label="Marketplace capabilities" className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
      {BENEFITS.map((item) => {
        const Icon = item.icon;
        return (
          <div
            key={item.title}
            className="flex items-start gap-3 rounded-lg border border-border bg-card p-4"
          >
            <div className="rounded-md bg-primary/10 p-2 text-primary shrink-0">
              <Icon className="h-4 w-4" />
            </div>
            <div>
              <h2 className="text-xs font-semibold text-foreground">{item.title}</h2>
              <p className="mt-0.5 text-xs leading-relaxed text-muted-foreground">{item.description}</p>
            </div>
          </div>
        );
      })}
    </section>
  );
}
