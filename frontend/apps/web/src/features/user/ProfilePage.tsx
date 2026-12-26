import { useQuery } from "@tanstack/react-query";
import { formatDate } from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { Separator } from "@yozora/ui/components/separator";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { StateView } from "@yozora/ui/components/state-view";
import { AlertCircle } from "lucide-react";
import { useEffect } from "react";
import { useWebAuth, webAuthStore, webUserApi } from "@/lib/client";
import { AvatarUploader } from "./AvatarUploader";
import { ProfileForm } from "./ProfileForm";

export function ProfilePage() {
  const accountId = useWebAuth((state) => state.account?.id);

  const profileQuery = useQuery({
    queryKey: ["web", "user", "me", accountId],
    queryFn: () => webUserApi.getProfile(),
    enabled: Boolean(accountId),
  });

  // 首次或重新进入资料页时，若远端昵称/头像已更新则静默对齐本地顶栏与侧栏摘要
  useEffect(() => {
    const profile = profileQuery.data;
    if (!profile) return;
    const current = webAuthStore.getState().account;
    if (
      current &&
      current.id === profile.id &&
      (current.nickname !== profile.nickname ||
        current.avatarUrl !== profile.avatarUrl)
    ) {
      webAuthStore.getState().setAccount(
        {
          ...current,
          nickname: profile.nickname,
          avatarUrl: profile.avatarUrl,
        },
        false,
      );
    }
  }, [profileQuery.data]);

  if (profileQuery.isLoading) {
    return (
      <section className="yozora-surface space-y-6 rounded-2xl p-6 sm:p-8">
        <Skeleton className="h-6 w-28" />
        <div className="flex items-center gap-4">
          <Skeleton className="size-18 rounded-full" />
          <div className="space-y-2">
            <Skeleton className="h-8 w-28" />
            <Skeleton className="h-3.5 w-48" />
          </div>
        </div>
        <Skeleton className="h-10 w-full max-w-md" />
        <Skeleton className="h-24 w-full max-w-md" />
      </section>
    );
  }

  if (profileQuery.isError || !profileQuery.data) {
    return (
      <StateView
        icon={<AlertCircle className="size-5" />}
        title="加载个人资料失败"
        description="请稍后重试"
        action={
          <Button variant="outline" onClick={() => void profileQuery.refetch()}>
            重新加载
          </Button>
        }
      />
    );
  }

  const profile = profileQuery.data;

  return (
    <section className="yozora-surface space-y-6 rounded-2xl p-6 sm:p-8">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h1 className="font-display text-xl font-semibold tracking-tight">
          个人资料
        </h1>
        <span className="text-xs text-muted-foreground">
          加入于 {formatDate(profile.createdAt)}
        </span>
      </div>

      <AvatarUploader
        nickname={profile.nickname}
        avatarUrl={profile.avatarUrl}
      />

      <Separator />

      <ProfileForm key={profile.id} profile={profile} />
    </section>
  );
}
