import {
  type AnimeCalendarGroup,
  BROADCAST_WEEKDAY_LABELS,
  BROADCAST_WEEKDAYS,
  type BroadcastWeekday,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { cn } from "@yozora/ui/lib/utils";
import dayjs from "dayjs";
import { ArrowRight } from "lucide-react";
import { motion } from "motion/react";
import { useEffect, useState } from "react";
import { Link } from "react-router";
import { AnimeCard, AnimeCardSkeleton } from "@/components/AnimeCard";

const DAY_INDEX_TO_WEEKDAY: readonly BroadcastWeekday[] = [
  "SUNDAY",
  "MONDAY",
  "TUESDAY",
  "WEDNESDAY",
  "THURSDAY",
  "FRIDAY",
  "SATURDAY",
];

export function getTodayWeekday(): BroadcastWeekday {
  return DAY_INDEX_TO_WEEKDAY[dayjs().day()] ?? "MONDAY";
}

export interface TodayScheduleStripProps {
  groups?: AnimeCalendarGroup[];
  isLoading: boolean;
  isError: boolean;
  onRetry: () => void;
}

/** 首页每日放送条（默认定位今天，支持就地切换星期，点击跳转完整时间表） */
export function TodayScheduleStrip({
  groups,
  isLoading,
  isError,
  onRetry,
}: TodayScheduleStripProps) {
  const today = getTodayWeekday();
  const [selectedDay, setSelectedDay] = useState<BroadcastWeekday>(today);
  const [userPicked, setUserPicked] = useState(false);

  // 若今天暂无连载更新且用户未手动切过，自动落到最近有更新的一天
  useEffect(() => {
    if (!groups || userPicked) return;
    const todayItems = groups.find((g) => g.weekday === today)?.items ?? [];
    if (todayItems.length > 0) return;
    const fallback = groups.find((g) => g.items.length > 0);
    if (fallback && fallback.weekday !== selectedDay) {
      setSelectedDay(fallback.weekday);
    }
  }, [groups, selectedDay, today, userPicked]);

  const currentItems =
    groups?.find((g) => g.weekday === selectedDay)?.items ?? [];

  return (
    <section className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex flex-wrap items-center gap-4">
          <h2 className="font-display text-xl font-semibold tracking-tight">
            新番放送
          </h2>

          <div className="yozora-surface inline-flex flex-wrap items-center rounded-full p-1">
            {BROADCAST_WEEKDAYS.map((day) => {
              const active = selectedDay === day;
              return (
                <button
                  key={day}
                  type="button"
                  onClick={() => {
                    setUserPicked(true);
                    setSelectedDay(day);
                  }}
                  className={cn(
                    "relative rounded-full px-3 py-1 text-xs font-medium transition-colors",
                    active
                      ? "text-primary-foreground"
                      : "text-muted-foreground hover:text-foreground",
                  )}
                >
                  {active && (
                    <motion.span
                      layoutId="home-schedule-day"
                      transition={{
                        type: "spring",
                        stiffness: 420,
                        damping: 32,
                      }}
                      className="absolute inset-0 rounded-full bg-primary"
                    />
                  )}
                  <span className="relative z-10">
                    {day === today ? "今天" : BROADCAST_WEEKDAY_LABELS[day]}
                  </span>
                </button>
              );
            })}
          </div>
        </div>

        <Link
          to={`/calendar?day=${selectedDay}`}
          className="inline-flex items-center gap-1 text-sm text-muted-foreground transition-colors hover:text-primary"
        >
          完整时间表
          <ArrowRight className="size-4" />
        </Link>
      </div>

      {isLoading ? (
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
          {Array.from({ length: 6 }, (_, idx) => `cal-sk-${idx}`).map((key) => (
            <AnimeCardSkeleton key={key} />
          ))}
        </div>
      ) : isError ? (
        <div className="yozora-surface flex items-center justify-between rounded-2xl px-5 py-4 text-sm text-muted-foreground">
          <span>放送时间表加载失败</span>
          <Button type="button" variant="outline" size="sm" onClick={onRetry}>
            重试
          </Button>
        </div>
      ) : currentItems.length === 0 ? (
        <div className="yozora-surface rounded-2xl py-10 text-center text-sm text-muted-foreground">
          {BROADCAST_WEEKDAY_LABELS[selectedDay]}暂无连载更新
        </div>
      ) : (
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
          {currentItems.slice(0, 6).map((anime) => (
            <AnimeCard key={anime.id} anime={anime} />
          ))}
        </div>
      )}
    </section>
  );
}
