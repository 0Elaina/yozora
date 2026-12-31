import {
  formatFileSize,
  getErrorMessage,
  isApiError,
  type MultipartUploadProgress,
  VIDEO_FILE_ACCEPT,
  validateVideoFile,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Button } from "@yozora/ui/components/button";
import { cn } from "@yozora/ui/lib/utils";
import {
  AlertCircle,
  FileVideo,
  Loader2,
  Pause,
  Play,
  Trash2,
  Upload,
} from "lucide-react";
import { type DragEvent, useEffect, useRef, useState } from "react";
import { toast } from "sonner";
import { adminEpisodeVideoApi, adminMultipartApi } from "@/lib/client";
import {
  clearSavedUploadSession,
  getSavedUploadSession,
  saveUploadSession,
} from "../support/upload-session-storage";

export interface EpisodeVideoUploaderProps {
  episodeId: string;
  hasProcessingVideo: boolean;
  hasActiveVideo: boolean;
  onUploadingChange?: (uploading: boolean) => void;
  onTranscodeStarted: () => void;
}

type UploadPhase = "idle" | "uploading" | "paused" | "triggering" | "error";

/** 单集大文件视频分片直传与转码触发器（支持暂停/继续、断点续传与取消清理） */
export function EpisodeVideoUploader({
  episodeId,
  hasProcessingVideo,
  hasActiveVideo,
  onUploadingChange,
  onTranscodeStarted,
}: EpisodeVideoUploaderProps) {
  const inputRef = useRef<HTMLInputElement | null>(null);
  const abortControllerRef = useRef<AbortController | null>(null);
  const activeSessionIdRef = useRef<string | null>(null);
  const completedFileIdRef = useRef<string | null>(null);

  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [phase, setPhase] = useState<UploadPhase>("idle");
  const [progress, setProgress] = useState<MultipartUploadProgress | null>(
    null,
  );
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [hasResumableSession, setHasResumableSession] = useState(false);
  const [isDragging, setIsDragging] = useState(false);
  const [isAborting, setIsAborting] = useState(false);

  const isBusy = phase === "uploading" || phase === "triggering";

  useEffect(() => {
    onUploadingChange?.(isBusy);
  }, [isBusy, onUploadingChange]);

  useEffect(() => {
    return () => {
      abortControllerRef.current?.abort();
    };
  }, []);

  const resetFileState = () => {
    setSelectedFile(null);
    setPhase("idle");
    setProgress(null);
    setErrorMessage(null);
    setHasResumableSession(false);
    activeSessionIdRef.current = null;
    completedFileIdRef.current = null;
    if (inputRef.current) {
      inputRef.current.value = "";
    }
  };

  const handleSelectFile = (file: File | null) => {
    if (!file || isBusy) return;
    const validationError = validateVideoFile(file);
    if (validationError) {
      setErrorMessage(validationError);
      return;
    }
    setErrorMessage(null);
    setProgress(null);
    setPhase("idle");
    setSelectedFile(file);
    const saved = getSavedUploadSession(episodeId, file);
    activeSessionIdRef.current = saved?.sessionId ?? null;
    completedFileIdRef.current = null;
    setHasResumableSession(Boolean(saved));
  };

  const handleDrop = (event: DragEvent<HTMLDivElement>) => {
    event.preventDefault();
    setIsDragging(false);
    if (hasProcessingVideo || isBusy) return;
    const dropped = event.dataTransfer.files[0] ?? null;
    handleSelectFile(dropped);
  };

  const handleStartUpload = async () => {
    if (!selectedFile || hasProcessingVideo || isBusy) return;
    setErrorMessage(null);

    if (completedFileIdRef.current) {
      setPhase("triggering");
      try {
        await adminEpisodeVideoApi.createEpisodeVideo(
          episodeId,
          completedFileIdRef.current,
        );
        toast.success("已提交后台异步转码");
        resetFileState();
        onTranscodeStarted();
      } catch (error) {
        setPhase("error");
        setErrorMessage(getErrorMessage(error, "触发视频转码失败，请重试"));
      }
      return;
    }

    setPhase("uploading");

    const controller = new AbortController();
    abortControllerRef.current = controller;
    const saved = getSavedUploadSession(episodeId, selectedFile);
    const resumeId = activeSessionIdRef.current ?? saved?.sessionId ?? null;

    try {
      const fileObject = await adminMultipartApi.uploadMultipartFile(
        selectedFile,
        {
          resumeSessionId: resumeId,
          signal: controller.signal,
          onSessionReady(session) {
            activeSessionIdRef.current = session.sessionId;
            saveUploadSession(episodeId, selectedFile, {
              sessionId: session.sessionId,
              expiresAt: session.expiresAt,
            });
          },
          onProgress(nextProgress) {
            setProgress(nextProgress);
          },
        },
      );

      clearSavedUploadSession(episodeId, selectedFile);
      activeSessionIdRef.current = null;
      completedFileIdRef.current = fileObject.id;
      setHasResumableSession(false);

      setPhase("triggering");
      await adminEpisodeVideoApi.createEpisodeVideo(episodeId, fileObject.id);
      toast.success("视频上传完成，已提交后台异步转码");
      resetFileState();
      onTranscodeStarted();
    } catch (error) {
      if (
        controller.signal.aborted ||
        (isApiError(error) && error.code === "UPLOAD_CANCELLED")
      ) {
        setPhase("paused");
        setHasResumableSession(Boolean(activeSessionIdRef.current));
        return;
      }
      setPhase("error");
      setHasResumableSession(Boolean(activeSessionIdRef.current));
      setErrorMessage(getErrorMessage(error, "视频上传或触发转码失败"));
    } finally {
      if (abortControllerRef.current === controller) {
        abortControllerRef.current = null;
      }
    }
  };

  const handlePause = () => {
    abortControllerRef.current?.abort();
  };

  const handleCancelAndAbort = async () => {
    if (!selectedFile) return;
    abortControllerRef.current?.abort();
    const sessionId =
      activeSessionIdRef.current ??
      getSavedUploadSession(episodeId, selectedFile)?.sessionId ??
      null;

    setIsAborting(true);
    try {
      if (sessionId) {
        await adminMultipartApi.abort(sessionId);
      }
    } catch {
      // 会话已过期或不存在时忽略，由对象存储生命周期兜底清理
    } finally {
      clearSavedUploadSession(episodeId, selectedFile);
      setIsAborting(false);
      resetFileState();
      toast.info("已取消上传并清理未合并分片");
    }
  };

  if (hasProcessingVideo) {
    return (
      <div className="rounded-xl border border-amber-500/35 bg-amber-500/10 p-4 text-sm text-amber-800 dark:text-amber-200">
        <div className="flex items-center gap-2 font-medium">
          <Loader2 className="size-4 animate-spin" />
          <span>当前分集已有视频正在转码中</span>
        </div>
        <p className="mt-1 text-xs opacity-90">
          同分集同时仅允许一条在途转码任务，请等待当前任务完成后再上传新版本。
        </p>
      </div>
    );
  }

  return (
    <div className="space-y-3 rounded-xl border border-border/80 bg-muted/20 p-4">
      <div className="flex items-center justify-between gap-2">
        <div>
          <h3 className="text-sm font-medium text-foreground">
            上传新视频并转码
          </h3>
          <p className="text-xs text-muted-foreground">
            支持 MP4 / M4V / MKV / WebM / MOV，最大 5GB，分片直传并支持断点续传
            {hasActiveVideo ? "；上传新版本不会中断当前生效播放源" : ""}
          </p>
        </div>
      </div>

      <input
        ref={inputRef}
        type="file"
        accept={VIDEO_FILE_ACCEPT}
        className="hidden"
        disabled={isBusy}
        onChange={(event) => {
          handleSelectFile(event.target.files?.[0] ?? null);
        }}
      />

      {!selectedFile ? (
        <section
          aria-label="视频拖拽上传区域"
          onDragOver={(event) => {
            event.preventDefault();
            setIsDragging(true);
          }}
          onDragLeave={() => setIsDragging(false)}
          onDrop={handleDrop}
          className={cn(
            "flex flex-col items-center justify-center gap-2 rounded-lg border border-dashed px-4 py-7 text-center transition-colors",
            isDragging
              ? "border-primary bg-primary/8"
              : "border-border/80 bg-background/60 hover:border-primary/50",
          )}
        >
          <div className="flex size-10 items-center justify-center rounded-full bg-primary/10 text-primary">
            <Upload className="size-5" />
          </div>
          <div className="space-y-0.5">
            <p className="text-sm font-medium text-foreground">
              拖拽视频文件到此处，或点击选择本地文件
            </p>
            <p className="text-xs text-muted-foreground">
              直传至私有原片桶后自动交由 FFmpeg 生成多清晰度 HLS
            </p>
          </div>
          <Button
            type="button"
            variant="outline"
            size="sm"
            className="mt-1"
            onClick={() => inputRef.current?.click()}
          >
            选择视频文件
          </Button>
        </section>
      ) : (
        <div className="space-y-3 rounded-lg border border-border/75 bg-background/90 p-3.5">
          <div className="flex items-start justify-between gap-3">
            <div className="flex min-w-0 items-center gap-2.5">
              <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary">
                <FileVideo className="size-4" />
              </div>
              <div className="min-w-0">
                <p className="truncate text-sm font-medium text-foreground">
                  {selectedFile.name}
                </p>
                <p className="font-mono text-xs text-muted-foreground">
                  {formatFileSize(selectedFile.size)}
                  {hasResumableSession && phase !== "uploading"
                    ? " · 检测到未完成上传，将继续续传"
                    : ""}
                </p>
              </div>
            </div>

            {!isBusy && (
              <Button
                type="button"
                variant="ghost"
                size="sm"
                className="h-7 px-2 text-xs text-muted-foreground"
                disabled={isAborting}
                onClick={() => inputRef.current?.click()}
              >
                重选
              </Button>
            )}
          </div>

          {(progress || phase === "triggering") && (
            <div className="space-y-1.5">
              <div className="h-2 w-full overflow-hidden rounded-full bg-muted">
                <div
                  className="h-full rounded-full bg-primary transition-[width] duration-200"
                  style={{
                    width: `${phase === "triggering" ? 100 : (progress?.percent ?? 0)}%`,
                  }}
                />
              </div>
              <div className="flex flex-wrap items-center justify-between gap-2 font-mono text-xs text-muted-foreground">
                <span>
                  {phase === "triggering"
                    ? "原片已合并，正在认领并触发转码..."
                    : progress?.phase === "completing"
                      ? "分片上传完成，正在服务端校验合片..."
                      : `${formatFileSize(progress?.uploadedBytes ?? 0)} / ${formatFileSize(selectedFile.size)} (${progress?.uploadedParts ?? 0}/${progress?.totalParts ?? "-"} 片)`}
                </span>
                <span>
                  {phase === "uploading" &&
                  progress &&
                  progress.bytesPerSecond > 0
                    ? `${formatFileSize(progress.bytesPerSecond)}/s · ${progress.percent}%`
                    : `${phase === "triggering" ? 100 : (progress?.percent ?? 0)}%`}
                </span>
              </div>
            </div>
          )}

          <div className="flex flex-wrap items-center gap-2 pt-0.5">
            {phase === "uploading" ? (
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={handlePause}
              >
                <Pause className="mr-1.5 size-3.5" />
                暂停上传
              </Button>
            ) : phase === "triggering" ? (
              <Button type="button" size="sm" disabled>
                <Loader2 className="mr-1.5 size-3.5 animate-spin" />
                提交转码中...
              </Button>
            ) : (
              <Button
                type="button"
                size="sm"
                disabled={isAborting}
                onClick={() => void handleStartUpload()}
              >
                <Play className="mr-1.5 size-3.5" />
                {phase === "paused" || phase === "error" || hasResumableSession
                  ? "继续上传"
                  : "开始上传并转码"}
              </Button>
            )}

            <Button
              type="button"
              variant="ghost"
              size="sm"
              disabled={phase === "triggering" || isAborting}
              className="text-muted-foreground hover:text-destructive"
              onClick={() => void handleCancelAndAbort()}
            >
              {isAborting ? (
                <Loader2 className="mr-1.5 size-3.5 animate-spin" />
              ) : (
                <Trash2 className="mr-1.5 size-3.5" />
              )}
              取消并放弃
            </Button>
          </div>
        </div>
      )}

      {errorMessage && (
        <Alert variant="destructive">
          <AlertCircle className="size-4" />
          <AlertDescription>{errorMessage}</AlertDescription>
        </Alert>
      )}
    </div>
  );
}
