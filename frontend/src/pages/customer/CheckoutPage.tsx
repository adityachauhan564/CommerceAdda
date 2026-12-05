import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Banknote, Building2, CreditCard, Lock, ShieldCheck, Smartphone, Store } from "lucide-react";
import { useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import { Link, useNavigate } from "react-router-dom";
import { z } from "zod";
import { EmptyState, ErrorAlert, TableSkeleton } from "@/components/common/AsyncState";
import { Breadcrumbs } from "@/components/common/Breadcrumbs";
import { PageHeader } from "@/components/common/PageHeader";
import { ProductImage } from "@/components/common/ProductImage";
import { StorefrontLayout } from "@/components/layout/StorefrontLayout";
import { Badge } from "@/components/ui/badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { useToast } from "@/contexts/ToastContext";
import { toApiError } from "@/lib/errors";
import { formatMoney, generateUuid, shortId } from "@/lib/format";
import { cartApi, orderApi, userApi, type CheckoutPayload } from "@/services/api";
import type { PaymentMethod } from "@/types/api";

const inlineAddressSchema = z.object({
  label: z.string().min(1, "Label is required"),
  recipientName: z.string().min(2, "Recipient name is required"),
  phone: z.string().min(6, "Phone number is required"),
  line1: z.string().min(3, "Address line 1 is required"),
  line2: z.string().optional(),
  city: z.string().min(2, "City is required"),
  state: z.string().min(2, "State is required"),
  postalCode: z.string().min(3, "Postal code is required"),
  country: z.string().min(2, "Country is required"),
});

type InlineAddressValues = z.infer<typeof inlineAddressSchema>;

const PAYMENT_OPTIONS: { value: PaymentMethod; title: string; subtitle: string; Icon: typeof CreditCard }[] = [
  { value: "CARD", title: "Credit / Debit Card", subtitle: "Visa, Mastercard, RuPay", Icon: CreditCard },
  { value: "UPI", title: "UPI Instant Pay", subtitle: "GPay, PhonePe, BHIM", Icon: Smartphone },
  { value: "NET_BANKING", title: "Net Banking", subtitle: "Direct bank authorization", Icon: Building2 },
  { value: "COD", title: "Cash on Delivery", subtitle: "Pay upon delivery confirmation", Icon: Banknote },
];

export function CheckoutPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { toast } = useToast();

  const [selectedAddressId, setSelectedAddressId] = useState<string>("inline");
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>("CARD");
  const [idempotencyKey] = useState<string>(() => generateUuid());
  const [submitError, setSubmitError] = useState<unknown>(null);

  const cartQuery = useQuery({ queryKey: ["cart"], queryFn: cartApi.getCart });
  const addressesQuery = useQuery({ queryKey: ["addresses"], queryFn: userApi.listAddresses });

  useEffect(() => {
    const list = addressesQuery.data ?? [];
    if (list.length > 0 && selectedAddressId === "inline") {
      const def = list.find((a) => a.isDefault) ?? list[0];
      setSelectedAddressId(def.id);
    }
  }, [addressesQuery.data, selectedAddressId]);

  const {
    register,
    trigger,
    getValues,
    formState: { errors },
  } = useForm<InlineAddressValues>({
    resolver: zodResolver(inlineAddressSchema),
    defaultValues: { country: "India", label: "Home" },
  });

  const checkoutMutation = useMutation({
    mutationFn: (payload: CheckoutPayload) => orderApi.checkout(payload, idempotencyKey),
    onSuccess: (order) => {
      queryClient.invalidateQueries({ queryKey: ["cart"] });
      queryClient.invalidateQueries({ queryKey: ["orders"] });
      toast({
        title: `Order ${order.orderNumber} submitted`,
        description: `Current status: ${order.status}`,
        variant: order.status === "CANCELLED" ? "warning" : "success",
      });
      navigate(`/orders/${order.id}/tracking`);
    },
    onError: (err) => {
      setSubmitError(err);
      toast({ title: "Checkout failed", description: toApiError(err).message, variant: "error" });
    },
  });

  const handlePlaceOrder = async () => {
    setSubmitError(null);
    let payload: CheckoutPayload;

    if (selectedAddressId !== "inline") {
      payload = { shippingAddressId: selectedAddressId, paymentMethod };
    } else {
      const valid = await trigger();
      if (!valid) {
        return;
      }
      const values = getValues();
      payload = {
        shippingAddress: {
          ...values,
          line2: values.line2?.trim() || undefined,
        },
        paymentMethod,
      };
    }
    checkoutMutation.mutate(payload);
  };

  const cart = cartQuery.data;

  return (
    <StorefrontLayout>
      <div className="space-y-6 pb-6">
        <Breadcrumbs
          items={[
            { label: "Home", to: "/" },
            { label: "Cart", to: "/cart" },
            { label: "Checkout" },
          ]}
        />

        <PageHeader
          title="Multi-Vendor Checkout"
          description="Confirm your shipping destination, review seller sub-orders, and authorize payment."
          actions={
            <Badge variant="outline" className="font-mono text-[11px]">
              Idempotency-Key: {shortId(idempotencyKey)}
            </Badge>
          }
        />

        {Boolean(submitError) && <ErrorAlert error={submitError} />}

        {cartQuery.isLoading || addressesQuery.isLoading ? (
          <TableSkeleton rows={5} />
        ) : !cart || cart.items.length === 0 ? (
          <EmptyState
            title="No items to check out"
            description="Your shopping cart is currently empty."
            action={
              <Link to="/products" className={buttonVariants()}>
                Return to Storefront
              </Link>
            }
          />
        ) : (
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
            <div className="space-y-6 lg:col-span-8">
              {/* Step 1: Shipping Address */}
              <Card>
                <CardHeader>
                  <CardTitle>1. Shipping Address</CardTitle>
                </CardHeader>
                <CardContent className="space-y-3">
                  {(addressesQuery.data ?? []).map((addr) => (
                    <label
                      key={addr.id}
                      className={`flex cursor-pointer items-start gap-3 rounded-lg border p-3.5 text-sm transition-colors ${
                        selectedAddressId === addr.id ? "border-primary bg-primary/5" : "border-border hover:bg-secondary/40"
                      }`}
                    >
                      <input
                        type="radio"
                        name="shippingAddress"
                        checked={selectedAddressId === addr.id}
                        onChange={() => setSelectedAddressId(addr.id)}
                        className="mt-1"
                      />
                      <div className="flex-1">
                        <div className="flex items-center justify-between gap-2">
                          <p className="font-semibold">
                            {addr.label} · {addr.recipientName}
                          </p>
                          {addr.isDefault && <Badge variant="success">Default</Badge>}
                        </div>
                        <p className="mt-0.5 text-xs text-muted-foreground">
                          {addr.line1}
                          {addr.line2 ? `, ${addr.line2}` : ""}, {addr.city}, {addr.state} {addr.postalCode}, {addr.country}
                        </p>
                        <p className="font-mono text-xs text-muted-foreground">{addr.phone}</p>
                      </div>
                    </label>
                  ))}

                  <label
                    className={`flex cursor-pointer items-center gap-3 rounded-lg border p-3 text-sm transition-colors ${
                      selectedAddressId === "inline" ? "border-primary bg-primary/5" : "border-border hover:bg-secondary/40"
                    }`}
                  >
                    <input
                      type="radio"
                      name="shippingAddress"
                      checked={selectedAddressId === "inline"}
                      onChange={() => setSelectedAddressId("inline")}
                    />
                    <span className="font-medium">Enter a new shipping address</span>
                  </label>

                  {selectedAddressId === "inline" && (
                    <div className="grid grid-cols-1 gap-3 pt-2 sm:grid-cols-2">
                      <div>
                        <Label htmlFor="chk-label">Label</Label>
                        <Input id="chk-label" aria-invalid={Boolean(errors.label)} {...register("label")} />
                        {errors.label && <p className="text-xs text-destructive">{errors.label.message}</p>}
                      </div>
                      <div>
                        <Label htmlFor="chk-rec">Recipient Name</Label>
                        <Input id="chk-rec" aria-invalid={Boolean(errors.recipientName)} {...register("recipientName")} />
                        {errors.recipientName && <p className="text-xs text-destructive">{errors.recipientName.message}</p>}
                      </div>
                      <div>
                        <Label htmlFor="chk-phone">Phone</Label>
                        <Input id="chk-phone" aria-invalid={Boolean(errors.phone)} {...register("phone")} />
                        {errors.phone && <p className="text-xs text-destructive">{errors.phone.message}</p>}
                      </div>
                      <div>
                        <Label htmlFor="chk-line1">Address Line 1</Label>
                        <Input id="chk-line1" aria-invalid={Boolean(errors.line1)} {...register("line1")} />
                        {errors.line1 && <p className="text-xs text-destructive">{errors.line1.message}</p>}
                      </div>
                      <div>
                        <Label htmlFor="chk-city">City</Label>
                        <Input id="chk-city" aria-invalid={Boolean(errors.city)} {...register("city")} />
                        {errors.city && <p className="text-xs text-destructive">{errors.city.message}</p>}
                      </div>
                      <div>
                        <Label htmlFor="chk-state">State</Label>
                        <Input id="chk-state" aria-invalid={Boolean(errors.state)} {...register("state")} />
                        {errors.state && <p className="text-xs text-destructive">{errors.state.message}</p>}
                      </div>
                      <div>
                        <Label htmlFor="chk-zip">Postal Code</Label>
                        <Input id="chk-zip" aria-invalid={Boolean(errors.postalCode)} {...register("postalCode")} />
                        {errors.postalCode && <p className="text-xs text-destructive">{errors.postalCode.message}</p>}
                      </div>
                      <div>
                        <Label htmlFor="chk-country">Country</Label>
                        <Input id="chk-country" aria-invalid={Boolean(errors.country)} {...register("country")} />
                        {errors.country && <p className="text-xs text-destructive">{errors.country.message}</p>}
                      </div>
                    </div>
                  )}
                </CardContent>
              </Card>

              {/* Step 2: Seller-Wise Sub-Order Breakdown */}
              <Card>
                <CardHeader>
                  <CardTitle>2. Seller-Wise Sub-Orders ({cart.sellerGroups.length})</CardTitle>
                </CardHeader>
                <CardContent className="space-y-4">
                  {cart.sellerGroups.map((group) => (
                    <div key={group.sellerId} className="rounded-lg border border-border p-3.5">
                      <div className="mb-2.5 flex items-center justify-between border-b border-border/70 pb-2 text-xs">
                        <span className="inline-flex items-center gap-1.5 font-mono font-semibold">
                          <Store className="h-3.5 w-3.5 text-primary" />
                          Seller {shortId(group.sellerId)}
                        </span>
                        <span className="font-mono font-bold tabular-nums">
                          {formatMoney(group.subtotal, cart.currency)}
                        </span>
                      </div>
                      <div className="space-y-2">
                        {group.items.map((item) => (
                          <div key={item.productId} className="flex items-center justify-between gap-3 text-xs">
                            <div className="flex min-w-0 items-center gap-2.5">
                              <div className="h-10 w-10 shrink-0 overflow-hidden rounded border border-border bg-muted">
                                <ProductImage src={item.imageUrl} alt={item.title} hint={item.sku} lazy={false} />
                              </div>
                              <div className="min-w-0">
                                <p className="truncate font-medium text-foreground">{item.title}</p>
                                <p className="font-mono text-[11px] text-muted-foreground">
                                  Qty {item.quantity} × {formatMoney(item.unitPrice, item.currency)}
                                </p>
                              </div>
                            </div>
                            <span className="font-mono font-medium tabular-nums">
                              {formatMoney(item.lineTotal, item.currency)}
                            </span>
                          </div>
                        ))}
                      </div>
                    </div>
                  ))}
                </CardContent>
              </Card>

              {/* Step 3: Payment Method */}
              <Card>
                <CardHeader>
                  <CardTitle>3. Payment Method</CardTitle>
                </CardHeader>
                <CardContent>
                  <div className="grid grid-cols-1 gap-3 sm:grid-cols-2" role="radiogroup" aria-label="Payment method">
                    {PAYMENT_OPTIONS.map((opt) => {
                      const Icon = opt.Icon;
                      const active = paymentMethod === opt.value;
                      return (
                        <button
                          key={opt.value}
                          type="button"
                          role="radio"
                          aria-checked={active}
                          onClick={() => setPaymentMethod(opt.value)}
                          className={`flex items-start gap-3 rounded-lg border p-3.5 text-left transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                            active ? "border-primary bg-primary/5" : "border-border hover:bg-secondary/40"
                          }`}
                        >
                          <Icon className={`mt-0.5 h-4 w-4 shrink-0 ${active ? "text-primary" : "text-muted-foreground"}`} />
                          <div>
                            <p className="text-sm font-semibold">{opt.title}</p>
                            <p className="text-xs text-muted-foreground">{opt.subtitle}</p>
                          </div>
                        </button>
                      );
                    })}
                  </div>
                </CardContent>
              </Card>
            </div>

            {/* Sticky Price Breakdown */}
            <div className="lg:col-span-4">
              <Card className="sticky top-24">
                <CardHeader>
                  <CardTitle>Final Breakdown</CardTitle>
                </CardHeader>
                <CardContent className="space-y-4">
                  <div className="space-y-2 text-sm">
                    <div className="flex justify-between">
                      <span className="text-muted-foreground">Items ({cart.totalQuantity})</span>
                      <span className="font-mono tabular-nums">{formatMoney(cart.grandTotal, cart.currency)}</span>
                    </div>
                    <div className="flex justify-between">
                      <span className="text-muted-foreground">Tax &amp; Shipping</span>
                      <span className="text-xs text-muted-foreground">Computed on submit</span>
                    </div>
                    <div className="flex justify-between border-t border-border pt-2.5 font-semibold text-navy">
                      <span>Estimated Subtotal</span>
                      <span className="font-mono text-base tabular-nums">
                        {formatMoney(cart.grandTotal, cart.currency)}
                      </span>
                    </div>
                  </div>

                  <Button
                    size="lg"
                    className="w-full"
                    disabled={checkoutMutation.isPending}
                    onClick={handlePlaceOrder}
                  >
                    <Lock className="h-4 w-4" />
                    {checkoutMutation.isPending ? "Submitting Order Saga..." : "Place Order"}
                  </Button>

                  <p className="flex items-start gap-1.5 text-[11px] leading-relaxed text-muted-foreground">
                    <ShieldCheck className="mt-0.5 h-3.5 w-3.5 text-success shrink-0" />
                    Retries preserve your Idempotency-Key so payments are never charged twice.
                  </p>
                </CardContent>
              </Card>
            </div>
          </div>
        )}
      </div>
    </StorefrontLayout>
  );
}
