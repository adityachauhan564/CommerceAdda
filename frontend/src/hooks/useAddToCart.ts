import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "@/contexts/AuthContext";
import { useToast } from "@/contexts/ToastContext";
import { toApiError } from "@/lib/errors";
import { cartApi } from "@/services/api";
import type { ProductResponse } from "@/types/api";

export function useAddToCart() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { isAuthenticated } = useAuth();
  const { toast } = useToast();
  const [addingProductId, setAddingProductId] = useState<string | null>(null);

  const mutation = useMutation({
    mutationFn: ({ productId, quantity }: { productId: string; quantity: number }) =>
      cartApi.addItem(productId, quantity),
    onSuccess: (_data, vars) => {
      queryClient.invalidateQueries({ queryKey: ["cart"] });
      toast({
        title: "Added to cart",
        description: `Added ${vars.quantity} item${vars.quantity > 1 ? "s" : ""} to your cart.`,
        variant: "success",
      });
    },
    onError: (err) => {
      const apiErr = toApiError(err);
      toast({ title: "Could not add item", description: apiErr.message, variant: "error" });
    },
    onSettled: () => setAddingProductId(null),
  });

  const addToCart = (product: ProductResponse, quantity = 1) => {
    if (!isAuthenticated) {
      navigate("/login", { state: { from: `/products/${product.slug}` } });
      return;
    }
    setAddingProductId(product.id);
    mutation.mutate({ productId: product.id, quantity });
  };

  return { addToCart, addingProductId };
}
