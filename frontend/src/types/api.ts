export type UserRole = "CUSTOMER" | "SELLER" | "ADMIN" | "OPERATIONS" | "SYSTEM";
export type SellerStatus = "PENDING_APPROVAL" | "APPROVED" | "REJECTED" | "SUSPENDED";
export type OrderStatus =
  | "PENDING"
  | "INVENTORY_RESERVED"
  | "PAYMENT_PENDING"
  | "PAYMENT_UNKNOWN"
  | "CONFIRMED"
  | "COMPENSATING"
  | "CANCELLED";
export type SubOrderStatus = "PENDING" | "CONFIRMED" | "PACKING" | "SHIPPED" | "DELIVERED" | "CANCELLED";
export type PaymentStatus = "CREATED" | "PROCESSING" | "SUCCEEDED" | "FAILED" | "UNKNOWN" | "REFUNDED";
export type PaymentMethod = "CARD" | "UPI" | "NET_BANKING" | "COD";
export type NotificationCategory = "ORDER" | "PAYMENT" | "MARKETING" | "SYSTEM";
export type NotificationChannel = "IN_APP" | "EMAIL";
export type NotificationStatus = "PENDING" | "SENT" | "FAILED" | "SKIPPED";

export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  correlationId?: string;
  timestamp?: string;
  errors?: Record<string, string>;
}

export interface PageResponse<T> {
  content: T[];
  number?: number;
  page?: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface UserSummary {
  id: string;
  email: string;
  fullName: string;
  phone?: string | null;
  roles: UserRole[];
  sellerId?: string | null;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: UserSummary;
}

export interface UserProfileResponse {
  id: string;
  email: string;
  fullName: string;
  phone?: string | null;
  active: boolean;
  roles: UserRole[];
  createdAt: string;
}

export interface AddressResponse {
  id: string;
  label: string;
  recipientName: string;
  phone: string;
  line1: string;
  line2?: string | null;
  city: string;
  state: string;
  postalCode: string;
  country: string;
  isDefault: boolean;
}

export interface SellerResponse {
  id: string;
  userId: string;
  storeName: string;
  storeSlug: string;
  taxId?: string | null;
  supportEmail: string;
  status: SellerStatus;
  rejectionReason?: string | null;
  reviewedAt?: string | null;
  createdAt: string;
}

export interface CategoryResponse {
  id: string;
  name: string;
  slug: string;
  description?: string | null;
  parentId?: string | null;
  active: boolean;
  createdAt: string;
}

export interface CategorySummary {
  id: string;
  name: string;
  slug: string;
}

export interface ProductImageResponse {
  id: string;
  url: string;
  altText?: string | null;
  displayOrder: number;
  primary: boolean;
}

export interface ProductAttributeResponse {
  id: string;
  key: string;
  value: string;
}

export interface ProductResponse {
  id: string;
  sellerId: string;
  sku: string;
  title: string;
  slug: string;
  description: string;
  price: number;
  currency: string;
  brand?: string | null;
  active: boolean;
  categories: CategorySummary[];
  images: ProductImageResponse[];
  attributes: ProductAttributeResponse[];
  createdAt: string;
  updatedAt: string;
}

export interface InventoryAvailabilityResponse {
  productId: string;
  sellerId: string;
  sku: string;
  availableQty: number;
  reservedQty: number;
  inStock: boolean;
}

export interface StockMovementResponse {
  id: string;
  inventoryItemId: string;
  orderId?: string | null;
  movementType: string;
  quantityDelta: number;
  reservedDelta: number;
  reason: string;
  createdBy?: string | null;
  createdAt: string;
}

export interface CartItemResponse {
  productId: string;
  sellerId: string;
  sku: string;
  title: string;
  slug: string;
  imageUrl?: string | null;
  unitPrice: number;
  currency: string;
  quantity: number;
  availableQty: number;
  inStock: boolean;
  availableForCheckout: boolean;
  lineTotal: number;
}

export interface SellerCartGroup {
  sellerId: string;
  subtotal: number;
  items: CartItemResponse[];
}

export interface CartResponse {
  cartId: string;
  userId: string;
  currency: string;
  totalItems: number;
  totalQuantity: number;
  grandTotal: number;
  sellerGroups: SellerCartGroup[];
  items: CartItemResponse[];
  updatedAt: string;
}

export interface CartValidationIssue {
  productId: string;
  code: string;
  message: string;
  requestedQty: number;
  availableQty: number;
}

export interface CartValidationResponse {
  valid: boolean;
  cart: CartResponse;
  issues: CartValidationIssue[];
}

export interface OrderItemResponse {
  id: string;
  productId: string;
  sellerId: string;
  sku: string;
  title: string;
  slug: string;
  imageUrl?: string | null;
  unitPrice: number;
  currency: string;
  quantity: number;
  lineTotal: number;
}

export interface SellerSubOrderResponse {
  id: string;
  orderId: string;
  sellerId: string;
  subOrderNumber: string;
  status: SubOrderStatus;
  currency: string;
  subtotalAmount: number;
  taxAmount: number;
  shippingAmount: number;
  totalAmount: number;
  trackingNumber?: string | null;
  carrier?: string | null;
  items: OrderItemResponse[];
  createdAt: string;
  updatedAt: string;
}

export interface OrderStatusHistoryResponse {
  id: string;
  fromStatus?: OrderStatus | null;
  toStatus: OrderStatus;
  reason?: string | null;
  actorId?: string | null;
  createdAt: string;
}

export interface SagaStateResponse {
  currentStep: string;
  status: string;
  failureReason?: string | null;
  retryCount: number;
  nextRetryAt?: string | null;
}

export interface ShippingAddressSnapshotResponse {
  label: string;
  recipientName: string;
  phone: string;
  line1: string;
  line2?: string | null;
  city: string;
  state: string;
  postalCode: string;
  country: string;
}

export interface OrderResponse {
  id: string;
  orderNumber: string;
  userId: string;
  status: OrderStatus;
  currency: string;
  subtotalAmount: number;
  taxAmount: number;
  shippingAmount: number;
  totalAmount: number;
  shippingAddress: ShippingAddressSnapshotResponse;
  paymentMethod: PaymentMethod;
  paymentReference?: string | null;
  correlationId?: string | null;
  cancellationReason?: string | null;
  sellerSubOrders: SellerSubOrderResponse[];
  statusHistory: OrderStatusHistoryResponse[];
  saga?: SagaStateResponse | null;
  createdAt: string;
  updatedAt: string;
}

export interface PaymentAttemptResponse {
  id: string;
  attemptNumber: number;
  attemptType: string;
  outcome: PaymentStatus;
  providerReference?: string | null;
  responseCode?: string | null;
  message?: string | null;
  createdAt: string;
}

export interface PaymentResponse {
  paymentId: string;
  orderId: string;
  userId: string;
  amount: number;
  currency: string;
  paymentMethod: string;
  status: PaymentStatus;
  providerReference?: string | null;
  failureReason?: string | null;
  idempotencyKey?: string | null;
  reconciliationAttempts: number;
  nextReconciliationAt?: string | null;
  refundReference?: string | null;
  refundedAt?: string | null;
  correlationId?: string | null;
  attempts: PaymentAttemptResponse[];
  createdAt: string;
  updatedAt: string;
}

export interface NotificationResponse {
  id: string;
  userId: string;
  orderId?: string | null;
  eventType: string;
  category: NotificationCategory;
  channel: NotificationChannel;
  template: string;
  title: string;
  message: string;
  recipientEmail?: string | null;
  status: NotificationStatus;
  read: boolean;
  readAt?: string | null;
  errorMessage?: string | null;
  correlationId?: string | null;
  createdAt: string;
  sentAt?: string | null;
}

export interface NotificationPreferenceResponse {
  userId: string;
  inAppEnabled: boolean;
  emailEnabled: boolean;
  orderUpdatesEnabled: boolean;
  paymentUpdatesEnabled: boolean;
  marketingEnabled: boolean;
  overrideEmail?: string | null;
  updatedAt: string;
}
