import type { UseQueryResult } from "@tanstack/react-query";
import type { InteractionStats, UserStats } from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { cn } from "@yozora/ui/lib/utils";
import { motion } from "motion/react";
import {
  Area,
  AreaChart,
  CartesianGrid,
  Legend,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";

export const TREND_DAY_OPTIONS = [7, 14, 30] as const;
export type TrendDays = (typeof TREND_DAY_OPTIONS)[number];

interface TooltipEntry {
  name?: string;
  value?: number;
  color?: string;
}

function GlassChartTooltip({
  active,
  label,
  payload,
}: {
  active?: boolean;
  label?: string;
  payload?: TooltipEntry[];
}) {
  if (!active || !payload?.length) return null;
  return (
    <div className="yozora-toast-glass min-w-36 space-y-1.5 rounded-xl px-3.5 py-2.5 text-xs">
      <p className="font-mono font-medium text-foreground">{label} (UTC)</p>
      <div className="space-y-1">
        {payload.map((entry) => (
          <div
            key={entry.name}
            className="flex items-center justify-between gap-4"
          >
            <span className="flex items-center gap-1.5 text-muted-foreground">
              <span
                className="size-2 rounded-full"
                style={{ backgroundColor: entry.color }}
              />
              {entry.name}
            </span>
            <span className="font-mono font-semibold text-foreground">
              {(entry.value ?? 0).toLocaleString()}
            </span>
          </div>
        ))}
      </div>
    </div>
  );
}

function formatShortDate(date: string): string {
  return date.length >= 10 ? date.slice(5) : date;
}

export interface DashboardTrendChartsProps {
  days: TrendDays;
  onDaysChange: (days: TrendDays) => void;
  userQuery: UseQueryResult<UserStats>;
  interactionQuery: UseQueryResult<InteractionStats>;
}

/** 后台概览双 Recharts 趋势图（近 7/14/30 天注册与互动趋势，使用 OKLCH 图表令牌） */
export function DashboardTrendCharts({
  days,
  onDaysChange,
  userQuery,
  interactionQuery,
}: DashboardTrendChartsProps) {
  return (
    <section className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="font-display text-base font-semibold">近期趋势</h2>
          <p className="text-xs text-muted-foreground">
            按 UTC 自然日分桶统计新增用户与未删除社区互动走势
          </p>
        </div>

        <div className="inline-flex items-center rounded-lg border border-border/80 bg-muted/45 p-0.5">
          {TREND_DAY_OPTIONS.map((opt) => {
            const active = days === opt;
            return (
              <button
                key={opt}
                type="button"
                onClick={() => onDaysChange(opt)}
                className={cn(
                  "relative rounded-md px-3 py-1 text-xs font-medium transition-colors",
                  active
                    ? "text-foreground"
                    : "text-muted-foreground hover:text-foreground",
                )}
              >
                {active && (
                  <motion.span
                    layoutId="dashboard-trend-days"
                    transition={{ type: "spring", stiffness: 420, damping: 32 }}
                    className="absolute inset-0 rounded-md bg-card shadow-xs ring-1 ring-border/70"
                  />
                )}
                <span className="relative z-10">近 {opt} 天</span>
              </button>
            );
          })}
        </div>
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <motion.div
          initial={{ opacity: 0, y: 10 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.26, delay: 0.08, ease: [0.22, 1, 0.36, 1] }}
          className="rounded-xl border border-border/80 bg-card p-5"
        >
          <div className="mb-4 flex items-baseline justify-between gap-2">
            <h3 className="text-sm font-semibold">每日新增用户</h3>
            {userQuery.data && (
              <span className="font-mono text-xs text-muted-foreground">
                近 {days} 天合计 +{userQuery.data.rangeNewUsers}
              </span>
            )}
          </div>

          {userQuery.isLoading ? (
            <Skeleton className="h-64 w-full rounded-lg" />
          ) : userQuery.isError ? (
            <div className="flex h-64 flex-col items-center justify-center gap-2 text-xs text-muted-foreground">
              <span>用户趋势加载失败</span>
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => void userQuery.refetch()}
              >
                重试
              </Button>
            </div>
          ) : (
            <div className="h-64 w-full">
              <ResponsiveContainer width="100%" height="100%">
                <AreaChart
                  data={userQuery.data?.dailyRegistrations ?? []}
                  margin={{ top: 8, right: 12, left: -16, bottom: 0 }}
                >
                  <defs>
                    <linearGradient
                      id="yozoraUserGrad"
                      x1="0"
                      y1="0"
                      x2="0"
                      y2="1"
                    >
                      <stop
                        offset="5%"
                        stopColor="var(--chart-1)"
                        stopOpacity={0.32}
                      />
                      <stop
                        offset="95%"
                        stopColor="var(--chart-1)"
                        stopOpacity={0.02}
                      />
                    </linearGradient>
                  </defs>
                  <CartesianGrid
                    strokeDasharray="3 3"
                    vertical={false}
                    stroke="var(--border)"
                    strokeOpacity={0.7}
                  />
                  <XAxis
                    dataKey="date"
                    tickFormatter={formatShortDate}
                    tick={{ fontSize: 11, fill: "var(--muted-foreground)" }}
                    axisLine={false}
                    tickLine={false}
                  />
                  <YAxis
                    allowDecimals={false}
                    tick={{ fontSize: 11, fill: "var(--muted-foreground)" }}
                    axisLine={false}
                    tickLine={false}
                  />
                  <Tooltip content={<GlassChartTooltip />} />
                  <Area
                    type="monotone"
                    dataKey="count"
                    name="新增用户"
                    stroke="var(--chart-1)"
                    strokeWidth={2.2}
                    fill="url(#yozoraUserGrad)"
                    activeDot={{ r: 4, strokeWidth: 0 }}
                  />
                </AreaChart>
              </ResponsiveContainer>
            </div>
          )}
        </motion.div>

        <motion.div
          initial={{ opacity: 0, y: 10 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.26, delay: 0.12, ease: [0.22, 1, 0.36, 1] }}
          className="rounded-xl border border-border/80 bg-card p-5"
        >
          <div className="mb-4 flex items-baseline justify-between gap-2">
            <h3 className="text-sm font-semibold">每日社区互动</h3>
            <span className="text-xs text-muted-foreground">
              弹幕 · 评价 · 评论
            </span>
          </div>

          {interactionQuery.isLoading ? (
            <Skeleton className="h-64 w-full rounded-lg" />
          ) : interactionQuery.isError ? (
            <div className="flex h-64 flex-col items-center justify-center gap-2 text-xs text-muted-foreground">
              <span>互动趋势加载失败</span>
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => void interactionQuery.refetch()}
              >
                重试
              </Button>
            </div>
          ) : (
            <div className="h-64 w-full">
              <ResponsiveContainer width="100%" height="100%">
                <LineChart
                  data={interactionQuery.data?.dailyTrends ?? []}
                  margin={{ top: 8, right: 12, left: -16, bottom: 0 }}
                >
                  <CartesianGrid
                    strokeDasharray="3 3"
                    vertical={false}
                    stroke="var(--border)"
                    strokeOpacity={0.7}
                  />
                  <XAxis
                    dataKey="date"
                    tickFormatter={formatShortDate}
                    tick={{ fontSize: 11, fill: "var(--muted-foreground)" }}
                    axisLine={false}
                    tickLine={false}
                  />
                  <YAxis
                    allowDecimals={false}
                    tick={{ fontSize: 11, fill: "var(--muted-foreground)" }}
                    axisLine={false}
                    tickLine={false}
                  />
                  <Tooltip content={<GlassChartTooltip />} />
                  <Legend
                    iconType="circle"
                    wrapperStyle={{ fontSize: 12, paddingTop: 6 }}
                  />
                  <Line
                    type="monotone"
                    dataKey="danmakuCount"
                    name="弹幕"
                    stroke="var(--chart-2)"
                    strokeWidth={2}
                    dot={false}
                    activeDot={{ r: 4 }}
                  />
                  <Line
                    type="monotone"
                    dataKey="reviewCount"
                    name="评价"
                    stroke="var(--chart-3)"
                    strokeWidth={2}
                    dot={false}
                    activeDot={{ r: 4 }}
                  />
                  <Line
                    type="monotone"
                    dataKey="commentCount"
                    name="评论"
                    stroke="var(--chart-4)"
                    strokeWidth={2}
                    dot={false}
                    activeDot={{ r: 4 }}
                  />
                </LineChart>
              </ResponsiveContainer>
            </div>
          )}
        </motion.div>
      </div>
    </section>
  );
}
