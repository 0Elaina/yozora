import { useMutation } from "@tanstack/react-query";
import {
  ADMIN_UPLOAD_MAX_BYTES,
  IMAGE_FILE_ACCEPT,
  isApiError,
  validateImageFile,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { ImageCropDialog } from "@yozora/ui/components/image-crop-dialog";
import { cn } from "@yozora/ui/lib/utils";
import { ImagePlus, Loader2, Trash2 } from "lucide-react";
import { type ChangeEvent, useEffect, useRef, useState } from "react";
import { toast } from "sonner";
import { adminFileApi } from "@/lib/client";

export interface AnimeImageValue {
  fileId: string | null;
  url: string | null;
}

export interface AnimeImageFieldProps {
  label: string;
  hint?: string;
  value: AnimeImageValue;
  onChange: (next: AnimeImageValue) => void;
  aspect: number;
  previewClassName: string;
  maxDimension: number;
  fileNameBase: string;
  allowRemove?: boolean;
  removeDisabledHint?: string;
  disabled?: boolean;
}

/** 管理端番剧封面（3:4）与头图（16:9）复用裁切直传控件 */
export function AnimeImageField({
  label,
  hint,
  value,
  onChange,
  aspect,
  previewClassName,
  maxDimension,
  fileNameBase,
  allowRemove = true,
  removeDisabledHint,
  disabled = false,
}: AnimeImageFieldProps) {
  const inputRef = useRef<HTMLInputElement>(null);
  const abortRef = useRef<AbortController | null>(null);
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [cropOpen, setCropOpen] = useState(false);
  const [uploadPercent, setUploadPercent] = useState(0);

  useEffect(() => {
    return () => {
      abortRef.current?.abort();
    };
  }, []);

  const cancelUpload = () => {
    abortRef.current?.abort();
    abortRef.current = null;
  };

  const uploadMutation = useMutation({
    networkMode: "always",
    meta: { silentError: true },
    mutationFn: async (croppedFile: File) => {
      const croppedError = validateImageFile(
        croppedFile,
        ADMIN_UPLOAD_MAX_BYTES,
      );
      if (croppedError) {
        throw new Error(croppedError);
      }

      abortRef.current?.abort();
      const controller = new AbortController();
      abortRef.current = controller;
      setUploadPercent(0);

      try {
        const uploaded = await adminFileApi.uploadFile(croppedFile, {
          visibility: "PUBLIC",
          onProgress: setUploadPercent,
          signal: controller.signal,
        });
        if (controller.signal.aborted) {
          return null;
        }
        return { fileId: uploaded.id, url: uploaded.url };
      } finally {
        if (abortRef.current === controller) {
          abortRef.current = null;
        }
      }
    },
    onSuccess(result) {
      if (!result) return;
      onChange(result);
      setCropOpen(false);
      setSelectedFile(null);
      toast.success(`${label}已上传，保存表单后生效`);
    },
  });

  const handleFileChange = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file) return;

    const validationError = validateImageFile(file, ADMIN_UPLOAD_MAX_BYTES);
    if (validationError) {
      toast.error(validationError);
      return;
    }

    setSelectedFile(file);
    setCropOpen(true);
  };

  return (
    <div className="space-y-2.5">
      <div className="flex items-center justify-between gap-2">
        <span className="text-sm font-medium text-foreground">{label}</span>
        {hint && <span className="text-xs text-muted-foreground">{hint}</span>}
      </div>

      <div
        className={cn(
          "relative overflow-hidden rounded-xl border border-border/80 bg-muted/40",
          previewClassName,
        )}
      >
        {value.url ? (
          <img
            src={value.url}
            alt={label}
            className="h-full w-full object-cover"
          />
        ) : (
          <div className="flex h-full w-full flex-col items-center justify-center gap-1.5 text-xs text-muted-foreground">
            <ImagePlus className="size-5 opacity-60" />
            <span>未设置{label}</span>
          </div>
        )}
      </div>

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
          disabled={disabled || uploadMutation.isPending}
          onClick={() => inputRef.current?.click()}
        >
          {uploadMutation.isPending ? (
            <Loader2 className="mr-1.5 size-3.5 animate-spin" />
          ) : (
            <ImagePlus className="mr-1.5 size-3.5" />
          )}
          {uploadMutation.isPending
            ? `上传中 ${uploadPercent}%`
            : value.url
              ? `更换${label}`
              : `上传${label}`}
        </Button>

        {value.url && allowRemove && (
          <Button
            type="button"
            variant="ghost"
            size="sm"
            disabled={disabled || uploadMutation.isPending}
            className="text-muted-foreground hover:text-destructive"
            onClick={() => onChange({ fileId: null, url: null })}
          >
            <Trash2 className="mr-1.5 size-3.5" />
            移除
          </Button>
        )}
      </div>

      {value.url && !allowRemove && removeDisabledHint && (
        <p className="text-xs text-muted-foreground">{removeDisabledHint}</p>
      )}

      <ImageCropDialog
        open={cropOpen}
        onOpenChange={(nextOpen) => {
          setCropOpen(nextOpen);
          if (!nextOpen) setSelectedFile(null);
        }}
        onCancel={cancelUpload}
        file={selectedFile}
        title={`裁切${label}`}
        aspect={aspect}
        cropShape="rect"
        maxDimension={maxDimension}
        fileNameBase={fileNameBase}
        confirmLabel={
          uploadMutation.isPending ? `上传中 ${uploadPercent}%` : "确认上传"
        }
        submitting={uploadMutation.isPending}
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
