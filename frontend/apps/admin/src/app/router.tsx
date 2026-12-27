import { createBrowserRouter } from "react-router";
import { AdminLoginPage } from "@/features/auth/AdminLoginPage";
import {
  AdminDashboardPlaceholder,
  AdminModulePlaceholder,
  AdminNotFoundPage,
} from "@/features/placeholder/AdminPlaceholderPage";
import { UsersPage } from "@/features/users/UsersPage";
import { AdminLayout } from "@/layouts/AdminLayout";
import { ADMIN_NAV_ITEMS } from "@/layouts/nav-config";
import { AdminGuestOnlyRoute, RequireAdminAuth } from "./guards";

const IMPLEMENTED_PATHS = new Set(["/", "/users"]);

const modulePlaceholderRoutes = ADMIN_NAV_ITEMS.filter(
  (item) => !IMPLEMENTED_PATHS.has(item.path),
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
          { path: "/users", element: <UsersPage /> },
          ...modulePlaceholderRoutes,
          { path: "*", element: <AdminNotFoundPage /> },
        ],
      },
    ],
  },
]);
