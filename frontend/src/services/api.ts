import { apiClient } from "@/lib/apiClient";
import type {
  AddressResponse,
  AuthResponse,
  CartResponse,
  CartValidationResponse,
  CategoryResponse,
  InventoryAvailabilityResponse,
  NotificationChannel,
  NotificationPreferenceResponse,
  NotificationResponse,
  NotificationStatus,
  OrderResponse,
  OrderStatus,
  PageResponse,
  PaymentMethod,
  PaymentResponse,
  PaymentStatus,
  ProductResponse,
  SellerResponse,
  SellerStatus,
  SellerSubOrderResponse,
  StockMovementResponse,
  SubOrderStatus,
  UserProfileResponse,
  UserRole,
} from "@/types/api";

export const authApi = {
  login: async (payload: { email: string; password: string }) =>
    (await apiClient.post<AuthResponse>("/api/v1/auth/login", payload)).data,
  register: async (payload: { email: string; password: string; fullName: string; phone?: string }) =>
    (await apiClient.post<AuthResponse>("/api/v1/auth/register", payload)).data,
  refresh: async () =>
    (await apiClient.post<AuthResponse>("/api/v1/auth/refresh")).data,
  logout: async () => {
    await apiClient.post("/api/v1/auth/logout");
  },
};

export const userApi = {
  getMe: async () =>
    (await apiClient.get<UserProfileResponse>("/api/v1/users/me")).data,
  updateMe: async (payload: { fullName: string; phone?: string }) =>
    (await apiClient.put<UserProfileResponse>("/api/v1/users/me", payload)).data,
  listAddresses: async () =>
    (await apiClient.get<AddressResponse[]>("/api/v1/users/me/addresses")).data,
  createAddress: async (payload: Omit<AddressResponse, "id">) =>
    (await apiClient.post<AddressResponse>("/api/v1/users/me/addresses", payload)).data,
  updateAddress: async (addressId: string, payload: Omit<AddressResponse, "id">) =>
    (await apiClient.put<AddressResponse>(`/api/v1/users/me/addresses/${addressId}`, payload)).data,
  deleteAddress: async (addressId: string) => {
    await apiClient.delete(`/api/v1/users/me/addresses/${addressId}`);
  },
  getMySeller: async () =>
    (await apiClient.get<SellerResponse>("/api/v1/sellers/me")).data,
  applyAsSeller: async (payload: {
    storeName: string;
    storeSlug: string;
    taxId?: string;
    supportEmail: string;
  }) => (await apiClient.post<SellerResponse>("/api/v1/sellers/register", payload)).data,
  listAdminUsers: async (page = 0, size = 20) =>
    (await apiClient.get<PageResponse<UserProfileResponse>>("/api/v1/admin/users", {
      params: { page, size },
    })).data,
  updateUserRoles: async (userId: string, roles: UserRole[]) =>
    (await apiClient.put<UserProfileResponse>(`/api/v1/admin/users/${userId}/roles`, { roles })).data,
  listAdminSellers: async (status?: SellerStatus | "", page = 0, size = 20) =>
    (await apiClient.get<PageResponse<SellerResponse>>("/api/v1/admin/sellers", {
      params: { ...(status ? { status } : {}), page, size },
    })).data,
  updateSellerStatus: async (sellerId: string, status: SellerStatus, rejectionReason?: string) =>
    (await apiClient.patch<SellerResponse>(`/api/v1/admin/sellers/${sellerId}/status`, {
      status,
      ...(rejectionReason ? { rejectionReason } : {}),
    })).data,
};

export interface ProductFilterParams {
  q?: string;
  category?: string;
  sellerId?: string;
  brand?: string;
  minPrice?: number;
  maxPrice?: number;
  page?: number;
  size?: number;
  sort?: string;
}

export interface ProductUpsertPayload {
  sku: string;
  title: string;
  slug: string;
  description: string;
  price: number;
  currency: string;
  brand?: string;
  active?: boolean;
  categoryIds?: string[];
  images?: { url: string; altText?: string; displayOrder: number; primary: boolean }[];
  attributes?: { key: string; value: string }[];
}

export const catalogApi = {
  listProducts: async (params: ProductFilterParams = {}) =>
    (await apiClient.get<PageResponse<ProductResponse>>("/api/v1/products", { params })).data,
  getProductBySlug: async (slug: string) =>
    (await apiClient.get<ProductResponse>(`/api/v1/products/slug/${encodeURIComponent(slug)}`)).data,
  listCategories: async () =>
    (await apiClient.get<CategoryResponse[]>("/api/v1/categories")).data,
  listSellerProducts: async (params: { active?: boolean; q?: string; page?: number; size?: number } = {}) =>
    (await apiClient.get<PageResponse<ProductResponse>>("/api/v1/seller/products", { params })).data,
  createSellerProduct: async (payload: ProductUpsertPayload) =>
    (await apiClient.post<ProductResponse>("/api/v1/seller/products", payload)).data,
  updateSellerProduct: async (productId: string, payload: ProductUpsertPayload) =>
    (await apiClient.put<ProductResponse>(`/api/v1/seller/products/${productId}`, payload)).data,
  toggleSellerProduct: async (productId: string, active: boolean) =>
    (await apiClient.patch<ProductResponse>(
      `/api/v1/seller/products/${productId}/${active ? "activate" : "deactivate"}`
    )).data,
  listAdminProducts: async (params: { active?: boolean; q?: string; page?: number; size?: number } = {}) =>
    (await apiClient.get<PageResponse<ProductResponse>>("/api/v1/admin/products", { params })).data,
  updateAdminProductStatus: async (productId: string, active: boolean) =>
    (await apiClient.patch<ProductResponse>(`/api/v1/admin/products/${productId}/status`, { active })).data,
};

export const inventoryApi = {
  getProductStock: async (productId: string) =>
    (await apiClient.get<InventoryAvailabilityResponse>(`/api/v1/inventory/products/${productId}`)).data,
  getBatchAvailability: async (productIds: string[]) => {
    if (productIds.length === 0) {
      return [];
    }
    return (
      await apiClient.get<InventoryAvailabilityResponse[]>("/api/v1/inventory/availability", {
        params: { productIds: productIds.join(",") },
      })
    ).data;
  },
  listSellerInventory: async (page = 0, size = 20) =>
    (await apiClient.get<PageResponse<InventoryAvailabilityResponse>>("/api/v1/seller/inventory", {
      params: { page, size },
    })).data,
  initializeStock: async (productId: string, sku: string, initialAvailableQty: number) =>
    (await apiClient.put<InventoryAvailabilityResponse>(`/api/v1/seller/inventory/${productId}`, {
      sku,
      initialAvailableQty,
    })).data,
  adjustStock: async (productId: string, delta: number, reason: string) =>
    (await apiClient.patch<InventoryAvailabilityResponse>(`/api/v1/seller/inventory/${productId}/stock`, {
      delta,
      reason,
    })).data,
  listMovements: async (productId: string, page = 0, size = 20) =>
    (await apiClient.get<PageResponse<StockMovementResponse>>(`/api/v1/seller/inventory/${productId}/movements`, {
      params: { page, size },
    })).data,
};

export const cartApi = {
  getCart: async () => (await apiClient.get<CartResponse>("/api/v1/cart")).data,
  addItem: async (productId: string, quantity: number) =>
    (await apiClient.post<CartResponse>("/api/v1/cart/items", { productId, quantity })).data,
  updateItem: async (productId: string, quantity: number) =>
    (await apiClient.put<CartResponse>(`/api/v1/cart/items/${productId}`, { quantity })).data,
  removeItem: async (productId: string) =>
    (await apiClient.delete<CartResponse>(`/api/v1/cart/items/${productId}`)).data,
  clearCart: async () => {
    await apiClient.delete("/api/v1/cart");
  },
  validateCart: async () =>
    (await apiClient.post<CartValidationResponse>("/api/v1/cart/validate")).data,
};

export interface CheckoutPayload {
  shippingAddressId?: string;
  shippingAddress?: {
    label: string;
    recipientName: string;
    phone: string;
    line1: string;
    line2?: string;
    city: string;
    state: string;
    postalCode: string;
    country: string;
  };
  paymentMethod: PaymentMethod;
  simulatedPaymentOutcome?: string;
}

export const orderApi = {
  checkout: async (payload: CheckoutPayload, idempotencyKey: string) =>
    (
      await apiClient.post<OrderResponse>("/api/v1/orders", payload, {
        headers: { "Idempotency-Key": idempotencyKey },
      })
    ).data,
  listMyOrders: async (status?: OrderStatus | "", page = 0, size = 10) =>
    (await apiClient.get<PageResponse<OrderResponse>>("/api/v1/orders", {
      params: { ...(status ? { status } : {}), page, size },
    })).data,
  getMyOrder: async (orderId: string) =>
    (await apiClient.get<OrderResponse>(`/api/v1/orders/${orderId}`)).data,
  cancelOrder: async (orderId: string, reason?: string) =>
    (await apiClient.post<OrderResponse>(`/api/v1/orders/${orderId}/cancel`, reason ? { reason } : {})).data,
  listSellerSubOrders: async (status?: SubOrderStatus | "", page = 0, size = 20) =>
    (await apiClient.get<PageResponse<SellerSubOrderResponse>>("/api/v1/seller/orders", {
      params: { ...(status ? { status } : {}), page, size },
    })).data,
  updateSellerSubOrderStatus: async (
    subOrderId: string,
    payload: { status: SubOrderStatus; trackingNumber?: string; carrier?: string }
  ) =>
    (await apiClient.patch<SellerSubOrderResponse>(`/api/v1/seller/orders/${subOrderId}/status`, payload)).data,
  listAdminOrders: async (status?: OrderStatus | "", page = 0, size = 20) =>
    (await apiClient.get<PageResponse<OrderResponse>>("/api/v1/admin/orders", {
      params: { ...(status ? { status } : {}), page, size },
    })).data,
  reconcileOrder: async (orderId: string) =>
    (await apiClient.post<OrderResponse>(`/api/v1/admin/orders/${orderId}/reconcile`)).data,
};

export const paymentApi = {
  listAdminPayments: async (status?: PaymentStatus | "", page = 0, size = 20) =>
    (await apiClient.get<PageResponse<PaymentResponse>>("/api/v1/admin/payments", {
      params: { ...(status ? { status } : {}), page, size },
    })).data,
  reconcilePayment: async (paymentId: string, resolvedOutcome: PaymentStatus, reason?: string) =>
    (
      await apiClient.post<PaymentResponse>(`/api/v1/admin/payments/${paymentId}/reconcile`, {
        resolvedOutcome,
        ...(reason ? { reason } : {}),
      })
    ).data,
  refundPayment: async (paymentId: string, reason?: string) =>
    (await apiClient.post<PaymentResponse>(`/api/v1/payments/${paymentId}/refund`, reason ? { reason } : {})).data,
};

export const notificationApi = {
  listMyNotifications: async (unreadOnly = false, page = 0, size = 20) =>
    (
      await apiClient.get<PageResponse<NotificationResponse>>("/api/v1/notifications", {
        params: { unreadOnly, page, size },
      })
    ).data,
  getUnreadCount: async () =>
    (await apiClient.get<{ unreadCount: number }>("/api/v1/notifications/unread-count")).data,
  markRead: async (notificationId: string) =>
    (await apiClient.patch<NotificationResponse>(`/api/v1/notifications/${notificationId}/read`)).data,
  markAllRead: async () =>
    (await apiClient.patch<{ updatedCount: number }>("/api/v1/notifications/read-all")).data,
  getPreferences: async () =>
    (await apiClient.get<NotificationPreferenceResponse>("/api/v1/notifications/preferences")).data,
  updatePreferences: async (payload: {
    inAppEnabled: boolean;
    emailEnabled: boolean;
    orderUpdatesEnabled: boolean;
    paymentUpdatesEnabled: boolean;
    marketingEnabled: boolean;
    overrideEmail?: string | null;
  }) =>
    (await apiClient.put<NotificationPreferenceResponse>("/api/v1/notifications/preferences", payload)).data,
  listAdminNotifications: async (
    params: { userId?: string; channel?: NotificationChannel | ""; status?: NotificationStatus | ""; page?: number; size?: number } = {}
  ) => {
    const cleanParams = Object.fromEntries(
      Object.entries(params).filter(([, v]) => v !== "" && v !== undefined)
    );
    return (
      await apiClient.get<PageResponse<NotificationResponse>>("/api/v1/admin/notifications", {
        params: cleanParams,
      })
    ).data;
  },
};

export const monitoringApi = {
  checkGatewayHealth: async () =>
    (await apiClient.get<{ status?: string }>("/actuator/health")).data,
};
