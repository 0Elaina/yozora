import { createBrowserRouter } from "react-router";
import { AdminLoginPage } from "@/features/auth/AdminLoginPage";
import {
  AdminDashboardPlaceholder,
  AdminModulePlaceholder,
  AdminNotFoundPage,
} from "@/features/placeholder/AdminPlaceholderPage";
import { AdminLayout } from "@/layouts/AdminLayout";
import { ADMIN_NAV_ITEMS } from "@/layouts/nav-config";
import { AdminGuestOnlyRoute, RequireAdminAuth } from "./guards";

const modulePlaceholderRoutes = ADMIN_NAV_ITEMS.filter(
  (item) => item.path !== "/",
).map((item) => ({
  path: item.path,
  element: <AdminModulePlaceholder item={item} />,
}));

export const adminRouter = createBrowserRouter([
  {
    element: <AdminGuestOnlyRoute />,
    children: [{ path: "/login", element: <AdminLoginPage /> }],
  },
  {
    element: <RequireAdminAuth />,
    children: [
      {
        element: <AdminLayout />,
        children: [
          { index: true, element: <AdminDashboardPlaceholder /> },
          ...modulePlaceholderRoutes,
          { path: "*", element: <AdminNotFoundPage /> },
        ],
      },
    ],
  },
]);
