import {
  DANMAKU_MODE_LABELS,
  formatDuration,
  type PublicDanmakuItem,
} from "@yozora/shared";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@yozora/ui/components/alert-dialog";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { cn } from "@yozora/ui/lib/utils";
import { MessageSquare, Trash2 } from "lucide-react";
import { useMemo, useState } from "react";

export interface WatchDanmakuPanelProps {
  danmakus: readonly PublicDanmakuItem[];
  isLoading: boolean;
  isError: boolean;
  onRetry: () => void;
  isAuthenticated: boolean;
  deletingId: string | null;
  onSeekTo: (seconds: number) => void;
  onDeleteDanmaku: (danmakuId: string) => void;
}

/** 播放页右侧时间轴弹幕列表与本人弹幕删除面板 */
export function WatchDanmakuPanel({
  danmakus,
  isLoading,
  isError,
  onRetry,
  isAuthenticated,
  deletingId,
  onSeekTo,
  onDeleteDanmaku,
}: WatchDanmakuPanelProps) {
  const [mineOnly, setMineOnly] = useState(false);
  const [pendingDelete, setPendingDelete] = useState<PublicDanmakuItem | null>(
    null,
  );

  const effectiveMineOnly = isAuthenticated && mineOnly;

  const myCount = useMemo(
    () => danmakus.filter((item) => item.mine).length,
    [danmakus],
  );

  const visibleList = useMemo(
    () => (effectiveMineOnly ? danmakus.filter((item) => item.mine) : danmakus),
    [danmakus, effectiveMineOnly],
  );

  return (
    <div className="flex flex-col gap-3">
      <div className="flex items-center justify-between gap-2 border-b border-border/60 pb-3">
        <span className="text-[13px] text-muted-foreground">
          已加载 {danmakus.length} 条弹幕
        </span>
        {isAuthenticated && (
          <button
            type="button"
            onClick={() => setMineOnly((prev) => !prev)}
            className={cn(
              "rounded-full px-3 py-1 text-[13px] font-medium transition-colors",
              mineOnly
                ? "bg-primary text-primary-foreground"
                : "bg-muted/60 text-muted-foreground hover:bg-muted hover:text-foreground",
            )}
          >
            仅看我的 ({myCount})
          </button>
        )}
      </div>

      {isLoading ? (
        <p className="py-10 text-center text-xs text-muted-foreground">
          正在加载弹幕...
        </p>
      ) : isError ? (
        <div className="flex flex-col items-center justify-center gap-2.5 py-10 text-center text-xs text-muted-foreground">
          <p>弹幕列表加载失败</p>
          <Button type="button" size="sm" variant="outline" onClick={onRetry}>
            重试
          </Button>
        </div>
      ) : visibleList.length === 0 ? (
        <div className="flex flex-col items-center justify-center gap-2 py-12 text-center text-xs text-muted-foreground">
          <MessageSquare className="size-6 opacity-45" />
          <p>
            {effectiveMineOnly ? "你在本集还没有发送过弹幕" : "本集暂无弹幕"}
          </p>
        </div>
      ) : (
        <div className="max-h-[440px] space-y-1 overflow-y-auto pr-1 xl:max-h-[520px]">
          {visibleList.map((item) => {
            const isDeleting = deletingId === item.id;
            return (
              <div
                key={item.id}
                className="group flex items-start gap-2 rounded-xl px-2.5 py-2 transition-colors hover:bg-muted/55"
              >
                <button
                  type="button"
                  onClick={() => onSeekTo(item.timeMs / 1000)}
                  title={`跳转至 ${formatDuration(item.timeMs / 1000)}（${DANMAKU_MODE_LABELS[item.mode]}）`}
                  className="flex min-w-0 flex-1 items-start gap-2 text-left"
                >
                  <span className="mt-0.5 shrink-0 font-mono text-xs text-muted-foreground transition-colors group-hover:text-primary">
                    {formatDuration(item.timeMs / 1000)}
                  </span>
                  <span
                    className="mt-1.5 size-2 shrink-0 rounded-full border border-border/70"
                    style={{ backgroundColor: item.color }}
                  />
                  <span className="min-w-0 flex-1 break-words text-[13px] leading-relaxed text-foreground/92">
                    {item.content}
                  </span>
                </button>

                {item.mine && (
                  <div className="flex shrink-0 items-center gap-1">
                    <Badge
                      variant="outline"
                      className="h-5 border-primary/35 bg-primary/10 px-1.5 text-xs text-primary"
                    >
                      我
                    </Badge>
                    <Button
                      type="button"
                      variant="ghost"
                      size="icon"
                      disabled={isDeleting}
                      aria-label="删除这条弹幕"
                      onClick={() => setPendingDelete(item)}
                      className="size-6 text-muted-foreground hover:text-destructive"
                    >
                      <Trash2 className="size-3.5" />
                    </Button>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}

      <AlertDialog
        open={Boolean(pendingDelete)}
        onOpenChange={(open) => {
          if (!open) setPendingDelete(null);
        }}
      >
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>删除这条弹幕？</AlertDialogTitle>
            <AlertDialogDescription>
              删除后该弹幕将不再在播放器与弹幕列表中展示，操作不可撤销。
            </AlertDialogDescription>
          </AlertDialogHeader>
          {pendingDelete && (
            <p className="rounded-xl border border-border/60 bg-muted/40 px-3 py-2 text-xs text-foreground">
              {pendingDelete.content}
            </p>
          )}
          <AlertDialogFooter>
            <AlertDialogCancel>取消</AlertDialogCancel>
            <AlertDialogAction
              onClick={() => {
                if (!pendingDelete) return;
                const id = pendingDelete.id;
                setPendingDelete(null);
                onDeleteDanmaku(id);
              }}
            >
              确认删除
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </div>
  );
}
