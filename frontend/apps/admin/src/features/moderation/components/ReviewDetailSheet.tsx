import {
  type AdminReviewItem,
  formatDateTime,
  type ModerableReviewStatus,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { Separator } from "@yozora/ui/components/separator";
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetFooter,
  SheetHeader,
  SheetTitle,
} from "@yozora/ui/components/sheet";
import {
  CheckCircle2,
  EyeOff,
  Filter,
  Star,
  ThumbsUp,
  Trash2,
} from "lucide-react";
import { motion } from "motion/react";
import { formatAnimeDisplay, formatUserDisplay } from "../lib/moderation-utils";
import { ModerationStatusBadge } from "./ModerationStatusBadge";

export interface ReviewDetailSheetProps {
  review: AdminReviewItem | null;
  mutating?: boolean;
  onClose: () => void;
  onFilterAnime: (animeId: string, animeTitle: string | null) => void;
  onFilterUser: (userId: string, label: string) => void;
  onToggleStatus: (
    item: AdminReviewItem,
    targetStatus: ModerableReviewStatus,
  ) => void;
  onRequestDelete: (item: AdminReviewItem) => void;
}

/** 评价完整内容与元数据详情抽屉 */
export function ReviewDetailSheet({
  review,
  mutating = false,
  onClose,
  onFilterAnime,
  onFilterUser,
  onToggleStatus,
  onRequestDelete,
}: ReviewDetailSheetProps) {
  const animeLabel = review
    ? formatAnimeDisplay(review.animeTitle, review.animeId)
    : "";
  const user = review
    ? formatUserDisplay(review.nickname, review.username, review.userId)
    : null;
  const userFilterLabel =
    review && user
      ? review.nickname
        ? `${review.nickname}${review.username ? ` (@${review.username})` : ""}`
        : user.primary
      : "";
  const isBlocked = review?.status === "BLOCKED";

  return (
    <Sheet
      open={Boolean(review)}
      onOpenChange={(open) => {
        if (!open) onClose();
      }}
    >
      <SheetContent side="right" className="sm:max-w-lg">
        <SheetHeader>
          <div className="flex flex-wrap items-center gap-2">
            <SheetTitle>评价详情</SheetTitle>
            {review && (
              <ModerationStatusBadge status={review.status} kind="review" />
            )}
          </div>
          <SheetDescription className="font-mono text-xs">
            {review ? `评价 #${review.id}` : ""}
          </SheetDescription>
        </SheetHeader>

        {review && user && (
          <>
            <motion.div
              key={review.id}
              initial={{ opacity: 0, y: 8 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ duration: 0.22, ease: [0.22, 1, 0.36, 1] }}
              className="flex-1 space-y-6 overflow-y-auto px-6 py-5"
            >
              <div className="flex flex-wrap items-center gap-3">
                <div className="inline-flex items-center gap-1.5 rounded-xl border border-amber-500/30 bg-amber-500/10 px-3 py-1.5 text-amber-700 dark:text-amber-300">
                  <Star className="size-4 fill-current" />
                  <span className="font-mono text-lg font-semibold leading-none">
                    {review.score}
                  </span>
                  <span className="text-xs opacity-75">/ 10</span>
                </div>

                <Badge variant="secondary" className="gap-1.5 px-2.5 py-1">
                  <ThumbsUp className="size-3.5" />
                  <span className="font-mono text-xs">
                    {review.likeCount} 赞
                  </span>
                </Badge>

                {!review.content && (
                  <Badge variant="outline" className="text-xs">
                    纯打分（无正文）
                  </Badge>
                )}
              </div>

              <div className="space-y-2">
                <p className="text-xs font-medium text-muted-foreground">
                  短评正文
                </p>
                <div className="rounded-xl border border-border/75 bg-card/85 p-4 text-sm leading-relaxed text-foreground">
                  {review.content ? (
                    <p className="whitespace-pre-wrap break-words">
                      {review.content}
                    </p>
                  ) : (
                    <p className="text-muted-foreground">
                      该用户仅提交了评分，未填写短评正文。
                    </p>
                  )}
                </div>
              </div>

              <Separator />

              <dl className="grid grid-cols-2 gap-x-4 gap-y-4 text-sm">
                <div className="col-span-2 space-y-1">
                  <dt className="text-xs text-muted-foreground">所属番剧</dt>
                  <dd className="flex items-center justify-between gap-2">
                    <span className="truncate font-medium">{animeLabel}</span>
                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      className="h-7 shrink-0 px-2 text-xs text-muted-foreground hover:text-primary"
                      onClick={() => {
                        onFilterAnime(review.animeId, review.animeTitle);
                        onClose();
                      }}
                    >
                      <Filter className="mr-1 size-3" />
                      只看该番
                    </Button>
                  </dd>
                </div>

                <div className="col-span-2 space-y-1">
                  <dt className="text-xs text-muted-foreground">发表用户</dt>
                  <dd className="flex items-center justify-between gap-2">
                    <div className="min-w-0">
                      <p className="truncate font-medium">{user.primary}</p>
                      <p className="truncate font-mono text-xs text-muted-foreground">
                        {user.secondary} · #{review.userId}
                      </p>
                    </div>
                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      className="h-7 shrink-0 px-2 text-xs text-muted-foreground hover:text-primary"
                      onClick={() => {
                        onFilterUser(review.userId, userFilterLabel);
                        onClose();
                      }}
                    >
                      <Filter className="mr-1 size-3" />
                      只看该用户
                    </Button>
                  </dd>
                </div>

                <div>
                  <dt className="text-xs text-muted-foreground">创建时间</dt>
                  <dd className="mt-1 font-mono text-xs">
                    {formatDateTime(review.createdAt)}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-muted-foreground">最近更新</dt>
                  <dd className="mt-1 font-mono text-xs">
                    {formatDateTime(review.updatedAt)}
                  </dd>
                </div>
              </dl>
            </motion.div>

            <SheetFooter className="flex-row items-center justify-between">
              <Button
                type="button"
                variant="destructive"
                size="sm"
                disabled={mutating}
                onClick={() => onRequestDelete(review)}
              >
                <Trash2 className="mr-1.5 size-4" />
                逻辑删除
              </Button>

              <Button
                type="button"
                variant={isBlocked ? "default" : "outline"}
                size="sm"
                disabled={mutating}
                onClick={() =>
                  onToggleStatus(review, isBlocked ? "NORMAL" : "BLOCKED")
                }
              >
                {isBlocked ? (
                  <>
                    <CheckCircle2 className="mr-1.5 size-4" />
                    恢复正常
                  </>
                ) : (
                  <>
                    <EyeOff className="mr-1.5 size-4" />
                    屏蔽评价
                  </>
                )}
              </Button>
            </SheetFooter>
          </>
        )}
      </SheetContent>
    </Sheet>
  );
}
