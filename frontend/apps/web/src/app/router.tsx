import { createBrowserRouter, Navigate } from "react-router";
import { ForgotPasswordPage } from "@/features/auth/ForgotPasswordPage";
import { LoginPage } from "@/features/auth/LoginPage";
import { OAuthCallbackPage } from "@/features/auth/OAuthCallbackPage";
import { RegisterPage } from "@/features/auth/RegisterPage";
import {
  WebHomePlaceholder,
  WebModulePlaceholder,
  WebNotFoundPage,
} from "@/features/placeholder/WebPlaceholderPage";
import { ProfilePage } from "@/features/user/ProfilePage";
import { SecurityPage } from "@/features/user/SecurityPage";
import { UserCenterLayout } from "@/features/user/UserCenterLayout";
import { MainLayout } from "@/layouts/MainLayout";
import { GuestOnlyRoute, RequireUserAuth } from "./guards";

export const webRouter = createBrowserRouter([
  {
    path: "/auth/oauth/callback",
    element: <OAuthCallbackPage />,
  },
  {
    element: <GuestOnlyRoute />,
    children: [
      { path: "/login", element: <LoginPage /> },
      { path: "/register", element: <RegisterPage /> },
      { path: "/forgot-password", element: <ForgotPasswordPage /> },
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
            element: <UserCenterLayout />,
            children: [
              { index: true, element: <Navigate to="/me/profile" replace /> },
              { path: "profile", element: <ProfilePage /> },
              { path: "security", element: <SecurityPage /> },
              {
                path: "favorites",
                element: <WebModulePlaceholder title="收藏" />,
              },
              {
                path: "history",
                element: <WebModulePlaceholder title="观看历史" />,
              },
            ],
          },
        ],
      },
      { path: "*", element: <WebNotFoundPage /> },
    ],
  },
]);
