import { useMutation } from "@tanstack/react-query";
import {
  getAvatarFallback,
  IMAGE_FILE_ACCEPT,
  isApiError,
  USER_UPLOAD_MAX_BYTES,
  type UserProfile,
  validateImageFile,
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
  AlertDialogTrigger,
} from "@yozora/ui/components/alert-dialog";
import {
  Avatar,
  AvatarFallback,
  AvatarImage,
} from "@yozora/ui/components/avatar";
import { Button } from "@yozora/ui/components/button";
import { ImageCropDialog } from "@yozora/ui/components/image-crop-dialog";
import { Camera, Loader2, Trash2 } from "lucide-react";
import { type ChangeEvent, useEffect, useRef, useState } from "react";
import { toast } from "sonner";
import {
  webAuthStore,
  webFileApi,
  webQueryClient,
  webUserApi,
} from "@/lib/client";

export interface AvatarUploaderProps {
  nickname: string;
  avatarUrl: string | null;
}

export function AvatarUploader({ nickname, avatarUrl }: AvatarUploaderProps) {
  const inputRef = useRef<HTMLInputElement>(null);
  const abortRef = useRef<AbortController | null>(null);
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [cropOpen, setCropOpen] = useState(false);
  const [uploadPercent, setUploadPercent] = useState(0);
  const [uploadStage, setUploadStage] = useState<
    "idle" | "uploading" | "saving"
  >("idle");

  useEffect(() => {
    return () => {
      abortRef.current?.abort();
    };
  }, []);

  const cancelUpload = () => {
    if (uploadStage === "saving") return;
    abortRef.current?.abort();
    abortRef.current = null;
  };

  const uploadMutation = useMutation({
    networkMode: "always",
    meta: { silentError: true },
    mutationFn: async (croppedFile: File) => {
      const ownerAccountId = webAuthStore.getState().account?.id ?? null;
      const croppedError = validateImageFile(
        croppedFile,
        USER_UPLOAD_MAX_BYTES,
      );
      if (croppedError) {
        throw new Error(croppedError);
      }

      abortRef.current?.abort();
      const controller = new AbortController();
      abortRef.current = controller;

      setUploadPercent(0);
      setUploadStage("uploading");
      try {
        const uploaded = await webFileApi.uploadFile(croppedFile, {
          visibility: "PUBLIC",
          onProgress: setUploadPercent,
          signal: controller.signal,
        });
        if (controller.signal.aborted) {
          return null;
        }
        setUploadStage("saving");
        await webUserApi.updateAvatar(uploaded.id);
        return { url: uploaded.url, ownerAccountId };
      } finally {
        if (abortRef.current === controller) {
          abortRef.current = null;
        }
        setUploadStage("idle");
      }
    },
    onSuccess(result) {
      if (!result) return;
      if (result.ownerAccountId) {
        webQueryClient.setQueryData<UserProfile>(
          ["web", "user", "me", result.ownerAccountId],
          (prev) => (prev ? { ...prev, avatarUrl: result.url } : prev),
        );
      }
      const current = webAuthStore.getState().account;
      if (current && current.id === result.ownerAccountId) {
        webAuthStore
          .getState()
          .setAccount({ ...current, avatarUrl: result.url });
      }
      void webQueryClient.invalidateQueries({ queryKey: ["web", "user"] });
      setCropOpen(false);
      setSelectedFile(null);
      toast.success("头像已更新");
    },
  });

  const removeMutation = useMutation({
    mutationFn: async () => {
      const ownerAccountId = webAuthStore.getState().account?.id ?? null;
      await webUserApi.removeAvatar();
      return ownerAccountId;
    },
    onSuccess(ownerAccountId) {
      if (ownerAccountId) {
        webQueryClient.setQueryData<UserProfile>(
          ["web", "user", "me", ownerAccountId],
          (prev) => (prev ? { ...prev, avatarUrl: null } : prev),
        );
      }
      const current = webAuthStore.getState().account;
      if (current && current.id === ownerAccountId) {
        webAuthStore.getState().setAccount({ ...current, avatarUrl: null });
      }
      void webQueryClient.invalidateQueries({ queryKey: ["web", "user"] });
      toast.success("头像已移除");
    },
  });

  const handleFileChange = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file) return;

    const validationError = validateImageFile(file, USER_UPLOAD_MAX_BYTES);
    if (validationError) {
      toast.error(validationError);
      return;
    }

    setSelectedFile(file);
    setCropOpen(true);
  };

  return (
    <div className="flex flex-wrap items-center gap-5">
      <Avatar className="size-18 ring-2 ring-border/70">
        <AvatarImage src={avatarUrl ?? undefined} alt={nickname} />
        <AvatarFallback className="bg-primary/15 text-lg font-semibold text-primary">
          {getAvatarFallback(nickname)}
        </AvatarFallback>
      </Avatar>

      <div className="space-y-2">
        <div className="flex flex-wrap items-center gap-2">
          <input
            ref={inputRef}
            type="file"
            accept={IMAGE_FILE_ACCEPT}
            onChange={handleFileChange}
            className="hidden"
          />
          <Button
            type="button"
            variant="outline"
            size="sm"
            disabled={uploadMutation.isPending || removeMutation.isPending}
            onClick={() => inputRef.current?.click()}
          >
            {uploadMutation.isPending ? (
              <Loader2 className="mr-1.5 size-4 animate-spin" />
            ) : (
              <Camera className="mr-1.5 size-4" />
            )}
            {uploadStage === "saving"
              ? "保存中..."
              : uploadStage === "uploading"
                ? `上传中 ${uploadPercent}%`
                : "更换头像"}
          </Button>

          {avatarUrl && (
            <AlertDialog>
              <AlertDialogTrigger asChild>
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  disabled={
                    uploadMutation.isPending || removeMutation.isPending
                  }
                  className="text-muted-foreground hover:text-destructive"
                >
                  <Trash2 className="mr-1.5 size-4" />
                  移除
                </Button>
              </AlertDialogTrigger>
              <AlertDialogContent>
                <AlertDialogHeader>
                  <AlertDialogTitle>移除当前头像？</AlertDialogTitle>
                  <AlertDialogDescription>
                    移除后将恢复默认首字头像，可随时重新上传。
                  </AlertDialogDescription>
                </AlertDialogHeader>
                <AlertDialogFooter>
                  <AlertDialogCancel>取消</AlertDialogCancel>
                  <AlertDialogAction onClick={() => removeMutation.mutate()}>
                    确认移除
                  </AlertDialogAction>
                </AlertDialogFooter>
              </AlertDialogContent>
            </AlertDialog>
          )}
        </div>
        <p className="text-xs text-muted-foreground">
          支持 JPG、PNG、WebP，大小不超过 5 MB
        </p>
      </div>

      <ImageCropDialog
        open={cropOpen}
        onOpenChange={(nextOpen) => {
          setCropOpen(nextOpen);
          if (!nextOpen) setSelectedFile(null);
        }}
        onCancel={cancelUpload}
        file={selectedFile}
        title="裁切头像"
        aspect={1}
        cropShape="round"
        maxDimension={512}
        fileNameBase="avatar"
        confirmLabel={
          uploadStage === "saving"
            ? "保存中..."
            : uploadStage === "uploading"
              ? `上传中 ${uploadPercent}%`
              : "保存头像"
        }
        submitting={uploadMutation.isPending}
        disableCancel={uploadStage === "saving"}
        onConfirm={async (croppedFile) => {
          try {
            await uploadMutation.mutateAsync(croppedFile);
          } catch (error) {
            if (isApiError(error) && error.code === "UPLOAD_CANCELLED") {
              return;
            }
            throw error;
          }
        }}
      />
    </div>
  );
}
