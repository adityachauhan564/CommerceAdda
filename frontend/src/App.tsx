import { Navigate, Route, Routes } from "react-router-dom";
import { ProtectedRoute } from "@/components/layout/ProtectedRoute";
import { AuthProvider } from "@/contexts/AuthContext";
import { ThemeProvider } from "@/contexts/ThemeContext";
import { ToastProvider } from "@/contexts/ToastContext";
import { AdminDashboardPage } from "@/pages/admin/AdminDashboardPage";
import { AdminMonitoringPage } from "@/pages/admin/AdminMonitoringPage";
import { AdminOrdersPage } from "@/pages/admin/AdminOrdersPage";
import { AdminPaymentsPage } from "@/pages/admin/AdminPaymentsPage";
import { AdminProductsPage } from "@/pages/admin/AdminProductsPage";
import { AdminSellersPage } from "@/pages/admin/AdminSellersPage";
import { AdminUsersPage } from "@/pages/admin/AdminUsersPage";
import { LoginPage } from "@/pages/auth/LoginPage";
import { RegisterPage } from "@/pages/auth/RegisterPage";
import { AddressesPage } from "@/pages/customer/AddressesPage";
import { CartPage } from "@/pages/customer/CartPage";
import { CheckoutPage } from "@/pages/customer/CheckoutPage";
import { NotificationsPage } from "@/pages/customer/NotificationsPage";
import { OrderHistoryPage } from "@/pages/customer/OrderHistoryPage";
import { OrderTrackingPage } from "@/pages/customer/OrderTrackingPage";
import { ProfilePage } from "@/pages/customer/ProfilePage";
import { SellerAnalyticsPage } from "@/pages/seller/SellerAnalyticsPage";
import { SellerDashboardPage } from "@/pages/seller/SellerDashboardPage";
import { SellerInventoryPage } from "@/pages/seller/SellerInventoryPage";
import { SellerOrdersPage } from "@/pages/seller/SellerOrdersPage";
import { SellerProductsPage } from "@/pages/seller/SellerProductsPage";
import { HomePage } from "@/pages/storefront/HomePage";
import { ProductDetailPage } from "@/pages/storefront/ProductDetailPage";
import { ProductListingPage } from "@/pages/storefront/ProductListingPage";

export default function App() {
  return (
    <ThemeProvider>
      <ToastProvider>
        <AuthProvider>
          <Routes>
            {/* Public Storefront & Auth */}
            <Route path="/" element={<HomePage />} />
            <Route path="/products" element={<ProductListingPage />} />
            <Route path="/products/:slug" element={<ProductDetailPage />} />
            <Route path="/login" element={<LoginPage />} />
            <Route path="/register" element={<RegisterPage />} />

            {/* Authenticated Customer & Account Routes */}
            <Route path="/cart" element={<ProtectedRoute allowedRoles={["CUSTOMER"]}><CartPage /></ProtectedRoute>} />
            <Route path="/checkout" element={<ProtectedRoute allowedRoles={["CUSTOMER"]}><CheckoutPage /></ProtectedRoute>} />
            <Route path="/orders" element={<ProtectedRoute allowedRoles={["CUSTOMER"]}><OrderHistoryPage /></ProtectedRoute>} />
            <Route path="/orders/:id/tracking" element={<ProtectedRoute allowedRoles={["CUSTOMER"]}><OrderTrackingPage /></ProtectedRoute>} />
            <Route path="/addresses" element={<ProtectedRoute allowedRoles={["CUSTOMER"]}><AddressesPage /></ProtectedRoute>} />
            <Route path="/profile" element={<ProtectedRoute><ProfilePage /></ProtectedRoute>} />
            <Route path="/notifications" element={<ProtectedRoute><NotificationsPage /></ProtectedRoute>} />

            {/* Seller Portal */}
            <Route path="/seller" element={<Navigate to="/seller/dashboard" replace />} />
            <Route path="/seller/dashboard" element={<ProtectedRoute allowedRoles={["SELLER"]}><SellerDashboardPage /></ProtectedRoute>} />
            <Route path="/seller/products" element={<ProtectedRoute allowedRoles={["SELLER"]}><SellerProductsPage /></ProtectedRoute>} />
            <Route path="/seller/inventory" element={<ProtectedRoute allowedRoles={["SELLER"]}><SellerInventoryPage /></ProtectedRoute>} />
            <Route path="/seller/orders" element={<ProtectedRoute allowedRoles={["SELLER"]}><SellerOrdersPage /></ProtectedRoute>} />
            <Route path="/seller/analytics" element={<ProtectedRoute allowedRoles={["SELLER"]}><SellerAnalyticsPage /></ProtectedRoute>} />

            {/* Admin & Operations Console */}
            <Route path="/admin" element={<Navigate to="/admin/dashboard" replace />} />
            <Route path="/admin/dashboard" element={<ProtectedRoute allowedRoles={["ADMIN", "OPERATIONS"]}><AdminDashboardPage /></ProtectedRoute>} />
            <Route path="/admin/users" element={<ProtectedRoute allowedRoles={["ADMIN"]}><AdminUsersPage /></ProtectedRoute>} />
            <Route path="/admin/sellers" element={<ProtectedRoute allowedRoles={["ADMIN", "OPERATIONS"]}><AdminSellersPage /></ProtectedRoute>} />
            <Route path="/admin/products" element={<ProtectedRoute allowedRoles={["ADMIN", "OPERATIONS"]}><AdminProductsPage /></ProtectedRoute>} />
            <Route path="/admin/orders" element={<ProtectedRoute allowedRoles={["ADMIN", "OPERATIONS"]}><AdminOrdersPage /></ProtectedRoute>} />
            <Route path="/admin/payments" element={<ProtectedRoute allowedRoles={["ADMIN", "OPERATIONS"]}><AdminPaymentsPage /></ProtectedRoute>} />
            <Route path="/admin/monitoring" element={<ProtectedRoute allowedRoles={["ADMIN", "OPERATIONS"]}><AdminMonitoringPage /></ProtectedRoute>} />

            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </AuthProvider>
      </ToastProvider>
    </ThemeProvider>
  );
}
