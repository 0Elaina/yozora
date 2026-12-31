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
  SheetHeader,
  SheetTitle,
} from "@yozora/ui/components/sheet";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { Ban, CheckCircle2 } from "lucide-react";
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
      <SheetContent className="w-full overflow-y-auto sm:max-w-md">
        <SheetHeader>
          <SheetTitle>用户详情</SheetTitle>
          <SheetDescription>查看账号信息与个人资料</SheetDescription>
        </SheetHeader>

        <div className="mt-2 space-y-6 px-4 pb-6">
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
            <>
              <div className="flex items-center gap-3.5">
                <Avatar className="size-14">
                  <AvatarImage
                    src={user.avatarUrl ?? undefined}
                    alt={user.nickname}
                  />
                  <AvatarFallback className="bg-primary/12 text-base font-semibold text-primary">
                    {getAvatarFallback(user.nickname)}
                  </AvatarFallback>
                </Avatar>
                <div className="min-w-0 space-y-1">
                  <div className="flex items-center gap-2">
                    <p className="truncate text-base font-semibold">
                      {user.nickname}
                    </p>
                    <UserStatusBadge status={user.status} />
                  </div>
                  <p className="truncate font-mono text-xs text-muted-foreground">
                    @{user.username}
                  </p>
                </div>
              </div>

              <div className="flex flex-wrap gap-2">
                {user.status !== "BANNED" && (
                  <Button
                    type="button"
                    variant="destructive"
                    size="sm"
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
                    disabled={mutating}
                    onClick={() =>
                      onRequestStatusChange(user.id, user.nickname, "ACTIVE")
                    }
                  >
                    <CheckCircle2 className="mr-1.5 size-4" />
                    恢复正常
                  </Button>
                )}
              </div>

              <Separator />

              <dl className="grid grid-cols-2 gap-x-4 gap-y-4 text-sm">
                <div className="col-span-2">
                  <dt className="text-xs text-muted-foreground">用户 ID</dt>
                  <dd className="mt-1 font-mono text-xs">{user.id}</dd>
                </div>
                <div className="col-span-2">
                  <dt className="text-xs text-muted-foreground">绑定邮箱</dt>
                  <dd className="mt-1 font-mono text-xs">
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
                      <span className="text-xs text-muted-foreground">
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
                  <dd className="mt-1">{formatDate(user.birthday)}</dd>
                </div>
                <div>
                  <dt className="text-xs text-muted-foreground">最近登录</dt>
                  <dd className="mt-1 font-mono text-xs">
                    {formatDateTime(user.lastLoginAt)}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-muted-foreground">注册时间</dt>
                  <dd className="mt-1 font-mono text-xs">
                    {formatDateTime(user.createdAt)}
                  </dd>
                </div>
                <div className="col-span-2">
                  <dt className="text-xs text-muted-foreground">个人简介</dt>
                  <dd className="mt-1 whitespace-pre-wrap text-foreground/90">
                    {user.bio || "未填写"}
                  </dd>
                </div>
              </dl>
            </>
          )}
        </div>
      </SheetContent>
    </Sheet>
  );
}
