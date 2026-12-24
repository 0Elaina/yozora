import { QueryClientProvider } from "@tanstack/react-query";
import {
  AppToaster,
  ThemeProvider,
} from "@yozora/ui/components/theme-provider";
import { TooltipProvider } from "@yozora/ui/components/tooltip";
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { RouterProvider } from "react-router";
import { adminRouter } from "./app/router";
import "./index.css";
import { adminQueryClient, bootstrapAdminAuth } from "./lib/client";

void bootstrapAdminAuth();

const rootElement = document.getElementById("root");
if (!rootElement) {
  throw new Error("未找到根节点 #root");
}

createRoot(rootElement).render(
  <StrictMode>
    <ThemeProvider defaultTheme="light" storageKey="yozora-admin-theme">
      <TooltipProvider>
        <QueryClientProvider client={adminQueryClient}>
          <RouterProvider router={adminRouter} />
          <AppToaster position="top-right" />
        </QueryClientProvider>
      </TooltipProvider>
    </ThemeProvider>
  </StrictMode>,
);
