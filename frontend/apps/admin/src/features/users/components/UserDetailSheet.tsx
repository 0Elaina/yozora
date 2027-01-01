import { useQuery } from "@tanstack/react-query";
import {
  ACCOUNT_STATUS_LABELS,
  type AccountStatus,
  formatDate,
  formatDateTime,
  getAvatarFallback,
  type ManageableAccountStatus,
  OAUTH_PROVIDER_LABELS,
  USER_GENDER_LABELS,
} from "@yozora/shared";
import {
  Avatar,
  AvatarFallback,
  AvatarImage,
} from "@yozora/ui/components/avatar";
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
import { Skeleton } from "@yozora/ui/components/skeleton";
import {
  Ban,
  CheckCircle2,
  MessageSquareMore,
  MessagesSquare,
  Star,
} from "lucide-react";
import { motion } from "motion/react";
import { Link } from "react-router";
import { adminUserApi } from "@/lib/client";

export function UserStatusBadge({ status }: { status: AccountStatus }) {
  if (status === "BANNED") {
    return <Badge variant="destructive">{ACCOUNT_STATUS_LABELS[status]}</Badge>;
  }
  if (status === "DISABLED") {
    return <Badge variant="secondary">{ACCOUNT_STATUS_LABELS[status]}</Badge>;
  }
  return (
    <Badge
      variant="outline"
      className="border-emerald-500/35 bg-emerald-500/10 text-emerald-600 dark:text-emerald-400"
    >
      {ACCOUNT_STATUS_LABELS[status]}
    </Badge>
  );
}

export interface UserDetailSheetProps {
  userId: string | null;
  onClose: () => void;
  onRequestStatusChange: (
    userId: string,
    nickname: string,
    targetStatus: ManageableAccountStatus,
  ) => void;
  mutating?: boolean;
}

export function UserDetailSheet({
  userId,
  onClose,
  onRequestStatusChange,
  mutating = false,
}: UserDetailSheetProps) {
  const detailQuery = useQuery({
    queryKey: ["admin", "users", "detail", userId],
    queryFn: () => adminUserApi.getUserDetail(userId as string),
    enabled: Boolean(userId),
  });

  const user = detailQuery.data;

  return (
    <Sheet
      open={Boolean(userId)}
      onOpenChange={(open) => {
        if (!open) onClose();
      }}
    >
      <SheetContent className="sm:max-w-md">
        <SheetHeader>
          <SheetTitle>用户详情</SheetTitle>
          <SheetDescription>查看账号信息与个人资料</SheetDescription>
        </SheetHeader>

        <div className="flex-1 space-y-6 overflow-y-auto px-6 py-5">
          {detailQuery.isLoading && (
            <div className="space-y-4">
              <div className="flex items-center gap-3">
                <Skeleton className="size-14 rounded-full" />
                <div className="space-y-2">
                  <Skeleton className="h-5 w-32" />
                  <Skeleton className="h-3.5 w-24" />
                </div>
              </div>
              <Skeleton className="h-24 w-full" />
              <Skeleton className="h-20 w-full" />
            </div>
          )}

          {detailQuery.isError && (
            <div className="space-y-3 rounded-xl border border-border/75 p-4 text-sm text-muted-foreground">
              <p>加载用户详情失败</p>
              <Button
                variant="outline"
                size="sm"
                onClick={() => void detailQuery.refetch()}
              >
                重试
              </Button>
            </div>
          )}

          {user && (
            <motion.div
              key={user.id}
              initial={{ opacity: 0, y: 8 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ duration: 0.22, ease: [0.22, 1, 0.36, 1] }}
              className="space-y-6"
            >
              <div className="flex items-center gap-4">
                <Avatar className="size-14 ring-1 ring-border/70">
                  <AvatarImage
                    src={user.avatarUrl ?? undefined}
                    alt={user.nickname}
                  />
                  <AvatarFallback className="bg-primary/12 text-base font-semibold text-primary">
                    {getAvatarFallback(user.nickname)}
                  </AvatarFallback>
                </Avatar>
                <div className="min-w-0 space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <p className="truncate text-base font-semibold text-foreground">
                      {user.nickname}
                    </p>
                    <UserStatusBadge status={user.status} />
                  </div>
                  <p className="truncate font-mono text-[13px] text-muted-foreground">
                    @{user.username}
                  </p>
                </div>
              </div>

              <Separator />

              <dl className="grid grid-cols-2 gap-x-5 gap-y-4 text-sm">
                <div className="col-span-2">
                  <dt className="text-xs text-muted-foreground">用户 ID</dt>
                  <dd className="mt-1 font-mono text-[13px] text-foreground">
                    {user.id}
                  </dd>
                </div>
                <div className="col-span-2">
                  <dt className="text-xs text-muted-foreground">绑定邮箱</dt>
                  <dd className="mt-1 font-mono text-[13px] text-foreground">
                    {user.email ?? "未绑定"}
                  </dd>
                </div>
                <div className="col-span-2">
                  <dt className="text-xs text-muted-foreground">第三方绑定</dt>
                  <dd className="mt-1.5 flex flex-wrap gap-1.5">
                    {user.oauthIdentities && user.oauthIdentities.length > 0 ? (
                      user.oauthIdentities.map((item) => (
                        <Badge
                          key={item.provider}
                          variant="secondary"
                          className="font-mono text-xs"
                        >
                          {OAUTH_PROVIDER_LABELS[item.provider]}
                          {item.providerUsername
                            ? ` · ${item.providerUsername}`
                            : ""}
                        </Badge>
                      ))
                    ) : (
                      <span className="text-sm text-muted-foreground">
                        未绑定
                      </span>
                    )}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-muted-foreground">性别</dt>
                  <dd className="mt-1">{USER_GENDER_LABELS[user.gender]}</dd>
                </div>
                <div>
                  <dt className="text-xs text-muted-foreground">生日</dt>
                  <dd className="mt-1 font-mono text-[13px]">
                    {formatDate(user.birthday)}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-muted-foreground">最近登录</dt>
                  <dd className="mt-1 font-mono text-[13px]">
                    {formatDateTime(user.lastLoginAt)}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-muted-foreground">注册时间</dt>
                  <dd className="mt-1 font-mono text-[13px]">
                    {formatDateTime(user.createdAt)}
                  </dd>
                </div>
                <div className="col-span-2">
                  <dt className="text-xs text-muted-foreground">个人简介</dt>
                  <dd className="mt-1 whitespace-pre-wrap text-sm leading-relaxed text-foreground/90">
                    {user.bio || "未填写"}
                  </dd>
                </div>
              </dl>

              <Separator />

              <div className="space-y-2.5">
                <p className="text-xs font-medium text-muted-foreground">
                  社区发言核查
                </p>
                <div className="grid grid-cols-3 gap-2">
                  <Button
                    asChild
                    variant="outline"
                    size="sm"
                    className="h-9 justify-center text-[13px]"
                  >
                    <Link to={`/danmakus?userId=${user.id}`} onClick={onClose}>
                      <MessagesSquare className="mr-1.5 size-3.5" />
                      弹幕
                    </Link>
                  </Button>
                  <Button
                    asChild
                    variant="outline"
                    size="sm"
                    className="h-9 justify-center text-[13px]"
                  >
                    <Link to={`/reviews?userId=${user.id}`} onClick={onClose}>
                      <Star className="mr-1.5 size-3.5" />
                      评价
                    </Link>
                  </Button>
                  <Button
                    asChild
                    variant="outline"
                    size="sm"
                    className="h-9 justify-center text-[13px]"
                  >
                    <Link to={`/comments?userId=${user.id}`} onClick={onClose}>
                      <MessageSquareMore className="mr-1.5 size-3.5" />
                      评论
                    </Link>
                  </Button>
                </div>
              </div>
            </motion.div>
          )}
        </div>

        {user && (
          <SheetFooter className="flex-row justify-end gap-2">
            {user.status !== "BANNED" && (
              <Button
                type="button"
                variant="destructive"
                size="sm"
                className="h-9 px-4"
                disabled={mutating}
                onClick={() =>
                  onRequestStatusChange(user.id, user.nickname, "BANNED")
                }
              >
                <Ban className="mr-1.5 size-4" />
                封禁账号
              </Button>
            )}
            {user.status !== "ACTIVE" && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="h-9 px-4"
                disabled={mutating}
                onClick={() =>
                  onRequestStatusChange(user.id, user.nickname, "ACTIVE")
                }
              >
                <CheckCircle2 className="mr-1.5 size-4" />
                恢复正常
              </Button>
            )}
          </SheetFooter>
        )}
      </SheetContent>
    </Sheet>
  );
}
