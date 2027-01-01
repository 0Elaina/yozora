import { createBrowserRouter } from "react-router";
import { AnimeExternalSyncPage } from "@/features/anime-sync/AnimeExternalSyncPage";
import { AnimeSyncPage } from "@/features/anime-sync/AnimeSyncPage";
import { AnimeEditPage } from "@/features/animes/AnimeEditPage";
import { AnimesPage } from "@/features/animes/AnimesPage";
import { AnimeWorkspaceLayout } from "@/features/animes/AnimeWorkspaceLayout";
import { AdminLoginPage } from "@/features/auth/AdminLoginPage";
import { CategoriesPage } from "@/features/categories/CategoriesPage";
import { AnimeEpisodesPage } from "@/features/episodes/AnimeEpisodesPage";
import { CommentsPage } from "@/features/moderation/CommentsPage";
import { DanmakusPage } from "@/features/moderation/DanmakusPage";
import { ReviewsPage } from "@/features/moderation/ReviewsPage";
import {
  AdminDashboardPlaceholder,
  AdminModulePlaceholder,
  AdminNotFoundPage,
} from "@/features/placeholder/AdminPlaceholderPage";
import { TagsPage } from "@/features/tags/TagsPage";
import { UsersPage } from "@/features/users/UsersPage";
import { VideosPage } from "@/features/videos/VideosPage";
import { AdminLayout } from "@/layouts/AdminLayout";
import { ADMIN_NAV_ITEMS } from "@/layouts/nav-config";
import { AdminGuestOnlyRoute, RequireAdminAuth } from "./guards";

const IMPLEMENTED_PATHS = new Set([
  "/",
  "/animes",
  "/anime-sync",
  "/users",
  "/categories",
  "/tags",
  "/videos",
  "/danmakus",
  "/reviews",
  "/comments",
]);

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
          { path: "/animes", element: <AnimesPage /> },
          { path: "/animes/new", element: <AnimeEditPage /> },
          {
            path: "/animes/:animeId",
            element: <AnimeWorkspaceLayout />,
            children: [
              { index: true, element: <AnimeEditPage /> },
              { path: "episodes", element: <AnimeEpisodesPage /> },
              { path: "sync", element: <AnimeExternalSyncPage /> },
            ],
          },
          { path: "/categories", element: <CategoriesPage /> },
          { path: "/tags", element: <TagsPage /> },
          { path: "/videos", element: <VideosPage /> },
          { path: "/anime-sync", element: <AnimeSyncPage /> },
          { path: "/danmakus", element: <DanmakusPage /> },
          { path: "/reviews", element: <ReviewsPage /> },
          { path: "/comments", element: <CommentsPage /> },
          { path: "/users", element: <UsersPage /> },
          ...modulePlaceholderRoutes,
          { path: "*", element: <AdminNotFoundPage /> },
        ],
      },
    ],
  },
]);
