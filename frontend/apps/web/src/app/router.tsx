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
      {
        path: "/animes",
        element: (
          <WebModulePlaceholder
            eyebrow="CATALOG · UPCOMING"
            title="番剧目录与全文搜索"
            description="将接入多维筛选（分类、标签、年份、季度、连载状态）、IK 分词全文检索与实时联想下拉。"
          />
        ),
      },
      {
        path: "/calendar",
        element: (
          <WebModulePlaceholder
            eyebrow="CALENDAR · UPCOMING"
            title="番剧放送日历"
            description="将按周一至周日展示当季与连载番剧排期，快速跳转番剧详情与最新分集。"
          />
        ),
      },
      {
        path: "/rankings",
        element: (
          <WebModulePlaceholder
            eyebrow="RANKINGS · UPCOMING"
            title="番剧多维排行榜"
            description="将展示综合热度、连载新番、高分口碑、热门收藏与热议弹幕五大榜单及主分类频道榜。"
          />
        ),
      },
      {
        element: <RequireUserAuth />,
        children: [
          {
            path: "/me",
            element: (
              <WebModulePlaceholder
                eyebrow="USER CENTER · PROTECTED"
                title="个人中心"
                description="路由守卫校验已通过。后续分支将在此落地个人资料与头像上传、修改密码、活跃会话管理、收藏夹、观看历史与我的评价评论。"
                showAccountCard
              />
            ),
          },
        ],
      },
      { path: "*", element: <WebNotFoundPage /> },
    ],
  },
]);
