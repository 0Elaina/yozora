import { createBrowserRouter } from "react-router";
import { LoginPage } from "@/features/auth/LoginPage";
import { RegisterPage } from "@/features/auth/RegisterPage";
import {
  WebHomePlaceholder,
  WebModulePlaceholder,
  WebNotFoundPage,
} from "@/features/placeholder/WebPlaceholderPage";
import { MainLayout } from "@/layouts/MainLayout";
import { GuestOnlyRoute, RequireUserAuth } from "./guards";

export const webRouter = createBrowserRouter([
  {
    element: <GuestOnlyRoute />,
    children: [
      { path: "/login", element: <LoginPage /> },
      { path: "/register", element: <RegisterPage /> },
    ],
  },
  {
    element: <MainLayout />,
    children: [
      { index: true, element: <WebHomePlaceholder /> },
      { path: "/animes", element: <WebModulePlaceholder title="番剧" /> },
      { path: "/calendar", element: <WebModulePlaceholder title="时间表" /> },
      { path: "/rankings", element: <WebModulePlaceholder title="排行榜" /> },
      {
        element: <RequireUserAuth />,
        children: [
          {
            path: "/me",
            element: <WebModulePlaceholder title="个人中心" showAccountCard />,
          },
        ],
      },
      { path: "*", element: <WebNotFoundPage /> },
    ],
  },
]);
