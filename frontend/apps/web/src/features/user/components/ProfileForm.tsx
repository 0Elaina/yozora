import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import {
  applyApiFieldErrors,
  getErrorMessage,
  USER_GENDER_LABELS,
  USER_GENDERS,
  type UserGender,
  type UserProfile,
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
import { Textarea } from "@yozora/ui/components/textarea";
import dayjs from "dayjs";
import { Loader2, X } from "lucide-react";
import { Controller, useForm } from "react-hook-form";
import { toast } from "sonner";
import { webAuthStore, webQueryClient, webUserApi } from "@/lib/client";

export interface ProfileFormProps {
  profile: UserProfile;
  submitDisabled?: boolean;
}

/** 独立资料编辑表单：接收最新服务端资料并保留用户正在编辑的脏字段 */
export function ProfileForm({
  profile,
  submitDisabled = false,
}: ProfileFormProps) {
  const form = useForm<UserProfileFormValues>({
    resolver: zodResolver(userProfileFormSchema),
    values: {
      nickname: profile.nickname,
      bio: profile.bio ?? "",
      gender: profile.gender,
      birthday: profile.birthday ?? "",
    },
    resetOptions: {
      keepDirtyValues: true,
    },
  });

  const updateMutation = useMutation({
    meta: { silentError: true },
    mutationFn: async (values: UserProfileFormValues) => {
      const ownerAccountId = webAuthStore.getState().account?.id ?? null;
      const cleaned: UserProfileFormValues = {
        nickname: values.nickname.trim(),
        bio: values.bio.trim(),
        gender: values.gender,
        birthday: values.birthday,
      };
      await webUserApi.updateProfile({
        nickname: cleaned.nickname,
        bio: cleaned.bio ? cleaned.bio : null,
        gender: cleaned.gender,
        birthday: cleaned.birthday ? cleaned.birthday : null,
      });
      return { ownerAccountId, cleaned };
    },
    onSuccess({ ownerAccountId, cleaned }) {
      if (ownerAccountId) {
        webQueryClient.setQueryData<UserProfile>(
          ["web", "user", "me", ownerAccountId],
          (prev) =>
            prev
              ? {
                  ...prev,
                  nickname: cleaned.nickname,
                  bio: cleaned.bio ? cleaned.bio : null,
                  gender: cleaned.gender,
                  birthday: cleaned.birthday ? cleaned.birthday : null,
                }
              : prev,
        );
      }
      form.reset(cleaned);
      const current = webAuthStore.getState().account;
      if (current && current.id === ownerAccountId) {
        webAuthStore.getState().setAccount({
          ...current,
          nickname: cleaned.nickname,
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

  const bioValue = form.watch("bio");
  const birthdayValue = form.watch("birthday");
  const todayIso = dayjs().format("YYYY-MM-DD");

  return (
    <form
      onSubmit={form.handleSubmit((values) => {
        if (submitDisabled) return;
        updateMutation.mutate(values);
      })}
      className="max-w-lg space-y-5"
      noValidate
    >
      <fieldset disabled={updateMutation.isPending} className="space-y-5">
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
                  disabled={updateMutation.isPending}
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
      </fieldset>

      <div className="pt-1">
        <Button
          type="submit"
          disabled={updateMutation.isPending || submitDisabled}
        >
          {updateMutation.isPending && (
            <Loader2 className="mr-2 size-4 animate-spin" />
          )}
          保存资料
        </Button>
      </div>
    </form>
  );
}
