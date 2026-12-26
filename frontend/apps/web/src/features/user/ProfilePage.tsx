import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery } from "@tanstack/react-query";
import {
  applyApiFieldErrors,
  formatDate,
  getErrorMessage,
  USER_GENDER_LABELS,
  USER_GENDERS,
  type UserGender,
  type UserProfileFormValues,
  userProfileFormSchema,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import { Label } from "@yozora/ui/components/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { Separator } from "@yozora/ui/components/separator";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { StateView } from "@yozora/ui/components/state-view";
import { Textarea } from "@yozora/ui/components/textarea";
import dayjs from "dayjs";
import { AlertCircle, Loader2, X } from "lucide-react";
import { useEffect } from "react";
import { Controller, useForm } from "react-hook-form";
import { toast } from "sonner";
import {
  useWebAuth,
  webAuthStore,
  webQueryClient,
  webUserApi,
} from "@/lib/client";
import { AvatarUploader } from "./AvatarUploader";

export function ProfilePage() {
  const accountId = useWebAuth((state) => state.account?.id);

  const profileQuery = useQuery({
    queryKey: ["web", "user", "me", accountId],
    queryFn: () => webUserApi.getProfile(),
    enabled: Boolean(accountId),
  });

  const form = useForm<UserProfileFormValues>({
    resolver: zodResolver(userProfileFormSchema),
    defaultValues: {
      nickname: "",
      bio: "",
      gender: "UNKNOWN",
      birthday: "",
    },
  });

  useEffect(() => {
    const profile = profileQuery.data;
    if (!profile) return;
    form.reset({
      nickname: profile.nickname,
      bio: profile.bio ?? "",
      gender: profile.gender,
      birthday: profile.birthday ?? "",
    });
  }, [profileQuery.data, form]);

  const updateMutation = useMutation({
    meta: { silentError: true },
    mutationFn: async (values: UserProfileFormValues) => {
      const ownerAccountId = webAuthStore.getState().account?.id ?? null;
      await webUserApi.updateProfile({
        nickname: values.nickname.trim(),
        bio: values.bio.trim() ? values.bio.trim() : null,
        gender: values.gender,
        birthday: values.birthday ? values.birthday : null,
      });
      return ownerAccountId;
    },
    onSuccess(ownerAccountId, values) {
      const current = webAuthStore.getState().account;
      if (current && current.id === ownerAccountId) {
        webAuthStore.getState().setAccount({
          ...current,
          nickname: values.nickname.trim(),
        });
      }
      void webQueryClient.invalidateQueries({ queryKey: ["web", "user"] });
      toast.success("资料已保存");
    },
    onError(error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (
          field === "nickname" ||
          field === "bio" ||
          field === "gender" ||
          field === "birthday"
        ) {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        toast.error(getErrorMessage(error, "保存资料失败"));
      }
    },
  });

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
  const bioValue = form.watch("bio");
  const birthdayValue = form.watch("birthday");
  const todayIso = dayjs().format("YYYY-MM-DD");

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

      <form
        onSubmit={form.handleSubmit((values) => updateMutation.mutate(values))}
        className="max-w-lg space-y-5"
        noValidate
      >
        <div className="space-y-1.5">
          <Label htmlFor="profile-username">用户名</Label>
          <Input
            id="profile-username"
            value={profile.username}
            disabled
            className="font-mono"
          />
        </div>

        <div className="space-y-1.5">
          <Label htmlFor="profile-nickname">昵称</Label>
          <Input
            id="profile-nickname"
            maxLength={48}
            aria-invalid={Boolean(form.formState.errors.nickname)}
            {...form.register("nickname")}
          />
          {form.formState.errors.nickname && (
            <p className="text-xs text-destructive">
              {form.formState.errors.nickname.message}
            </p>
          )}
        </div>

        <div className="grid gap-4 sm:grid-cols-2">
          <div className="space-y-1.5">
            <Label htmlFor="profile-gender">性别</Label>
            <Controller
              control={form.control}
              name="gender"
              render={({ field }) => (
                <Select
                  value={field.value}
                  onValueChange={(value) => field.onChange(value as UserGender)}
                >
                  <SelectTrigger id="profile-gender" className="w-full">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    {USER_GENDERS.map((gender) => (
                      <SelectItem key={gender} value={gender}>
                        {USER_GENDER_LABELS[gender]}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              )}
            />
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="profile-birthday">生日</Label>
            <div className="flex items-center gap-1.5">
              <Input
                id="profile-birthday"
                type="date"
                max={todayIso}
                aria-invalid={Boolean(form.formState.errors.birthday)}
                {...form.register("birthday")}
              />
              {birthdayValue && (
                <Button
                  type="button"
                  variant="ghost"
                  size="icon"
                  aria-label="清空生日"
                  onClick={() =>
                    form.setValue("birthday", "", { shouldDirty: true })
                  }
                >
                  <X className="size-4" />
                </Button>
              )}
            </div>
            {form.formState.errors.birthday && (
              <p className="text-xs text-destructive">
                {form.formState.errors.birthday.message}
              </p>
            )}
          </div>
        </div>

        <div className="space-y-1.5">
          <div className="flex items-center justify-between">
            <Label htmlFor="profile-bio">个人简介</Label>
            <span className="font-mono text-xs text-muted-foreground">
              {bioValue.length}/200
            </span>
          </div>
          <Textarea
            id="profile-bio"
            rows={4}
            maxLength={200}
            placeholder="介绍一下自己"
            aria-invalid={Boolean(form.formState.errors.bio)}
            {...form.register("bio")}
          />
          {form.formState.errors.bio && (
            <p className="text-xs text-destructive">
              {form.formState.errors.bio.message}
            </p>
          )}
        </div>

        <div className="pt-1">
          <Button type="submit" disabled={updateMutation.isPending}>
            {updateMutation.isPending && (
              <Loader2 className="mr-2 size-4 animate-spin" />
            )}
            保存资料
          </Button>
        </div>
      </form>
    </section>
  );
}
