import { createBrowserRouter, Navigate } from "react-router";
import { AnimeDetailPage } from "@/features/anime/AnimeDetailPage";
import { ForgotPasswordPage } from "@/features/auth/ForgotPasswordPage";
import { LoginPage } from "@/features/auth/LoginPage";
import { OAuthCallbackPage } from "@/features/auth/OAuthCallbackPage";
import { RegisterPage } from "@/features/auth/RegisterPage";
import { CalendarPage } from "@/features/calendar/CalendarPage";
import { CatalogPage } from "@/features/catalog/CatalogPage";
import { HomePage } from "@/features/home/HomePage";
import {
  WebModulePlaceholder,
  WebNotFoundPage,
} from "@/features/placeholder/WebPlaceholderPage";
import { RankingsPage } from "@/features/rankings/RankingsPage";
import { ProfilePage } from "@/features/user/ProfilePage";
import { SecurityPage } from "@/features/user/SecurityPage";
import { UserCenterLayout } from "@/features/user/UserCenterLayout";
import { WatchPage } from "@/features/watch/WatchPage";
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
      { index: true, element: <HomePage /> },
      { path: "/animes", element: <CatalogPage /> },
      { path: "/animes/:animeId", element: <AnimeDetailPage /> },
      {
        path: "/animes/:animeId/watch/:episodeId",
        element: <WatchPage />,
      },
      { path: "/calendar", element: <CalendarPage /> },
      { path: "/rankings", element: <RankingsPage /> },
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
