import {
  type AdminReviewItem,
  formatDateTime,
  type ModerableReviewStatus,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Separator } from "@yozora/ui/components/separator";
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetHeader,
  SheetTitle,
} from "@yozora/ui/components/sheet";
import { Star, ThumbsUp } from "lucide-react";
import { motion } from "motion/react";
import { formatAnimeDisplay, formatUserDisplay } from "../lib/moderation-utils";
import {
  DetailFilterRow,
  ModerationDetailFooter,
} from "./ModerationDetailParts";
import { ModerationStatusBadge } from "./ModerationStatusBadge";

export interface ReviewDetailSheetProps {
  review: AdminReviewItem | null;
  mutating?: boolean;
  onClose: () => void;
  onFilterAnime: (animeId: string) => void;
  onFilterUser: (userId: string) => void;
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
  const user = review
    ? formatUserDisplay(review.nickname, review.username, review.userId)
    : null;
  const isBlocked = review?.status === "BLOCKED";

  return (
    <Sheet open={Boolean(review)} onOpenChange={(open) => !open && onClose()}>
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
              <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-border/70 bg-muted/25 px-4 py-3">
                <div className="inline-flex items-baseline gap-1.5 text-amber-700 dark:text-amber-300">
                  <Star className="size-4 self-center fill-current" />
                  <span className="font-mono text-2xl font-semibold leading-none">
                    {review.score}
                  </span>
                  <span className="text-xs text-muted-foreground">/ 10</span>
                </div>
                <div className="flex items-center gap-3 text-[13px] text-muted-foreground">
                  <span className="inline-flex items-center gap-1.5 font-mono">
                    <ThumbsUp className="size-3.5" />
                    {review.likeCount} 赞
                  </span>
                  {!review.content && (
                    <Badge variant="secondary" className="text-xs font-normal">
                      纯打分
                    </Badge>
                  )}
                </div>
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
                <DetailFilterRow
                  label="所属番剧"
                  actionLabel="只看该番"
                  onAction={() => {
                    onFilterAnime(review.animeId);
                    onClose();
                  }}
                >
                  <p className="truncate font-medium">
                    {formatAnimeDisplay(review.animeTitle, review.animeId)}
                  </p>
                </DetailFilterRow>

                <DetailFilterRow
                  label="发表用户"
                  actionLabel="只看该用户"
                  onAction={() => {
                    onFilterUser(review.userId);
                    onClose();
                  }}
                >
                  <p className="truncate font-medium">{user.primary}</p>
                  <p className="truncate font-mono text-xs text-muted-foreground">
                    {user.secondary} · #{review.userId}
                  </p>
                </DetailFilterRow>

                <div>
                  <dt className="text-xs text-muted-foreground">创建时间</dt>
                  <dd className="mt-1 font-mono text-[13px]">
                    {formatDateTime(review.createdAt)}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-muted-foreground">最近更新</dt>
                  <dd className="mt-1 font-mono text-[13px]">
                    {formatDateTime(review.updatedAt)}
                  </dd>
                </div>
              </dl>
            </motion.div>

            <ModerationDetailFooter
              isBlocked={Boolean(isBlocked)}
              deleteLabel="逻辑删除"
              blockLabel="屏蔽评价"
              mutating={mutating}
              onDelete={() => onRequestDelete(review)}
              onToggleStatus={() =>
                onToggleStatus(review, isBlocked ? "NORMAL" : "BLOCKED")
              }
            />
          </>
        )}
      </SheetContent>
    </Sheet>
  );
}
