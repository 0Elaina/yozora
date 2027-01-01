import {
  type AdminCommentItem,
  COMMENT_TARGET_TYPE_LABELS,
  formatDateTime,
  type ModerableCommentStatus,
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
  CornerDownRight,
  EyeOff,
  Filter,
  MessageSquare,
  ThumbsUp,
  Trash2,
} from "lucide-react";
import { motion } from "motion/react";
import {
  formatAnimeDisplay,
  formatEpisodeDisplay,
  formatUserDisplay,
} from "../lib/moderation-utils";
import { ModerationStatusBadge } from "./ModerationStatusBadge";

export interface CommentDetailSheetProps {
  comment: AdminCommentItem | null;
  mutating?: boolean;
  onClose: () => void;
  onFilterRoot: (rootId: string) => void;
  onFilterAnime: (animeId: string, animeTitle: string | null) => void;
  onFilterEpisode: (
    animeId: string,
    animeTitle: string | null,
    episodeId: string,
  ) => void;
  onFilterUser: (userId: string, label: string) => void;
  onToggleStatus: (
    item: AdminCommentItem,
    targetStatus: ModerableCommentStatus,
  ) => void;
  onRequestDelete: (item: AdminCommentItem) => void;
}

/** 评论完整内容与楼中楼上下文详情抽屉 */
export function CommentDetailSheet({
  comment,
  mutating = false,
  onClose,
  onFilterRoot,
  onFilterAnime,
  onFilterEpisode,
  onFilterUser,
  onToggleStatus,
  onRequestDelete,
}: CommentDetailSheetProps) {
  const isRoot = comment?.rootId === null;
  const targetRootId = comment ? (comment.rootId ?? comment.id) : null;
  const animeLabel = comment
    ? formatAnimeDisplay(comment.animeTitle, comment.animeId)
    : "";
  const episodeLabel =
    comment && comment.targetType === "EPISODE"
      ? formatEpisodeDisplay(
          comment.episodeType,
          comment.episodeNumber,
          comment.episodeTitle,
          comment.targetId,
        )
      : null;
  const user = comment
    ? formatUserDisplay(comment.nickname, comment.username, comment.userId)
    : null;
  const userFilterLabel =
    comment && user
      ? comment.nickname
        ? `${comment.nickname}${comment.username ? ` (@${comment.username})` : ""}`
        : user.primary
      : "";
  const isBlocked = comment?.status === "BLOCKED";

  return (
    <Sheet
      open={Boolean(comment)}
      onOpenChange={(open) => {
        if (!open) onClose();
      }}
    >
      <SheetContent side="right" className="sm:max-w-lg">
        <SheetHeader>
          <div className="flex flex-wrap items-center gap-2">
            <SheetTitle>评论详情</SheetTitle>
            {comment && (
              <>
                <Badge variant={isRoot ? "default" : "secondary"}>
                  {isRoot ? "主楼" : "楼中楼回复"}
                </Badge>
                <ModerationStatusBadge status={comment.status} kind="comment" />
              </>
            )}
          </div>
          <SheetDescription className="font-mono text-xs">
            {comment ? `评论 #${comment.id}` : ""}
          </SheetDescription>
        </SheetHeader>

        {comment && user && (
          <>
            <motion.div
              key={comment.id}
              initial={{ opacity: 0, y: 8 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ duration: 0.22, ease: [0.22, 1, 0.36, 1] }}
              className="flex-1 space-y-6 overflow-y-auto px-6 py-5"
            >
              <div className="flex flex-wrap items-center gap-2">
                <Badge variant="outline">
                  {COMMENT_TARGET_TYPE_LABELS[comment.targetType]}
                </Badge>
                {isRoot && (
                  <Badge variant="secondary" className="gap-1.5">
                    <MessageSquare className="size-3.5" />
                    <span className="font-mono text-xs">
                      {comment.replyCount} 回复
                    </span>
                  </Badge>
                )}
                <Badge variant="secondary" className="gap-1.5">
                  <ThumbsUp className="size-3.5" />
                  <span className="font-mono text-xs">
                    {comment.likeCount} 赞
                  </span>
                </Badge>
              </div>

              {!isRoot && (
                <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-border/70 bg-muted/45 px-3.5 py-2.5 text-xs">
                  <div className="flex items-center gap-1.5 text-muted-foreground">
                    <CornerDownRight className="size-3.5 shrink-0" />
                    <span>
                      归属主楼{" "}
                      <span className="font-mono text-foreground">
                        #{comment.rootId}
                      </span>
                      {comment.replyToNickname && (
                        <>
                          {" · 回复 "}
                          <span className="font-medium text-foreground">
                            @{comment.replyToNickname}
                          </span>
                        </>
                      )}
                    </span>
                  </div>
                  {targetRootId && (
                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      className="h-7 px-2 text-xs text-primary hover:text-primary"
                      onClick={() => {
                        onFilterRoot(targetRootId);
                        onClose();
                      }}
                    >
                      查看同楼回复
                    </Button>
                  )}
                </div>
              )}

              <div className="space-y-2">
                <p className="text-xs font-medium text-muted-foreground">
                  评论正文
                </p>
                <div className="rounded-xl border border-border/75 bg-card/85 p-4 text-sm leading-relaxed text-foreground">
                  <p className="whitespace-pre-wrap break-words">
                    {comment.content}
                  </p>
                </div>
              </div>

              {isRoot && targetRootId && (
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  className="w-full justify-center"
                  onClick={() => {
                    onFilterRoot(targetRootId);
                    onClose();
                  }}
                >
                  <MessageSquare className="mr-1.5 size-4" />
                  筛选该主楼下的全部子回复（当前 {comment.replyCount} 条可见）
                </Button>
              )}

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
                        onFilterAnime(comment.animeId, comment.animeTitle);
                        onClose();
                      }}
                    >
                      <Filter className="mr-1 size-3" />
                      只看该番
                    </Button>
                  </dd>
                </div>

                {episodeLabel && (
                  <div className="col-span-2 space-y-1">
                    <dt className="text-xs text-muted-foreground">挂载分集</dt>
                    <dd className="flex items-center justify-between gap-2">
                      <span className="truncate text-foreground/90">
                        {episodeLabel}
                      </span>
                      <Button
                        type="button"
                        variant="ghost"
                        size="sm"
                        className="h-7 shrink-0 px-2 text-xs text-muted-foreground hover:text-primary"
                        onClick={() => {
                          onFilterEpisode(
                            comment.animeId,
                            comment.animeTitle,
                            comment.targetId,
                          );
                          onClose();
                        }}
                      >
                        <Filter className="mr-1 size-3" />
                        只看该分集
                      </Button>
                    </dd>
                  </div>
                )}

                <div className="col-span-2 space-y-1">
                  <dt className="text-xs text-muted-foreground">发表用户</dt>
                  <dd className="flex items-center justify-between gap-2">
                    <div className="min-w-0">
                      <p className="truncate font-medium">{user.primary}</p>
                      <p className="truncate font-mono text-xs text-muted-foreground">
                        {user.secondary} · #{comment.userId}
                      </p>
                    </div>
                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      className="h-7 shrink-0 px-2 text-xs text-muted-foreground hover:text-primary"
                      onClick={() => {
                        onFilterUser(comment.userId, userFilterLabel);
                        onClose();
                      }}
                    >
                      <Filter className="mr-1 size-3" />
                      只看该用户
                    </Button>
                  </dd>
                </div>

                <div>
                  <dt className="text-xs text-muted-foreground">发表时间</dt>
                  <dd className="mt-1 font-mono text-xs">
                    {formatDateTime(comment.createdAt)}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-muted-foreground">最近更新</dt>
                  <dd className="mt-1 font-mono text-xs">
                    {formatDateTime(comment.updatedAt)}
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
                onClick={() => onRequestDelete(comment)}
              >
                <Trash2 className="mr-1.5 size-4" />
                {isRoot ? "删除主楼" : "逻辑删除"}
              </Button>

              <Button
                type="button"
                variant={isBlocked ? "default" : "outline"}
                size="sm"
                disabled={mutating}
                onClick={() =>
                  onToggleStatus(comment, isBlocked ? "NORMAL" : "BLOCKED")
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
                    {isRoot ? "屏蔽整楼" : "屏蔽回复"}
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
