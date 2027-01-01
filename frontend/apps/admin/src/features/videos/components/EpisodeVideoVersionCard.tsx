import {
  type AdminEpisodeVideoVersion,
  formatDateTime,
  formatDuration,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import {
  AlertCircle,
  CheckCircle2,
  Play,
  RotateCcw,
  Trash2,
  Unlink,
} from "lucide-react";
import { ActiveVideoBadge, VideoStatusBadge } from "./VideoStatusBadge";

export interface EpisodeVideoVersionCardProps {
  version: AdminEpisodeVideoVersion;
  hasProcessingVideo: boolean;
  isUploading: boolean;
  mutating: boolean;
  onPreview: (version: AdminEpisodeVideoVersion) => void;
  onRetry: (version: AdminEpisodeVideoVersion) => void;
  onActivate: (version: AdminEpisodeVideoVersion) => void;
  onClearActive: () => void;
  onDelete: (version: AdminEpisodeVideoVersion) => void;
}

/** 单个分集视频版本卡片：展示清晰度/分辨率/失败原因与状态对应的治理动作 */
export function EpisodeVideoVersionCard({
  version,
  hasProcessingVideo,
  isUploading,
  mutating,
  onPreview,
  onRetry,
  onActivate,
  onClearActive,
  onDelete,
}: EpisodeVideoVersionCardProps) {
  const canPreview =
    version.status === "READY" && Boolean(version.masterPlaylistUrl);
  const canActivate = version.status === "READY" && !version.active;
  const canRetry =
    version.status === "FAILED" && !hasProcessingVideo && !isUploading;
  const canDelete = !version.active && version.status !== "PROCESSING";

  const specParts = [
    version.sourceWidth && version.sourceHeight
      ? `${version.sourceWidth}×${version.sourceHeight}`
      : null,
    version.durationSeconds !== null
      ? formatDuration(version.durationSeconds)
      : null,
    `第 ${version.attemptCount} 次尝试`,
  ].filter(Boolean);

  const timeLabel = version.finishedAt
    ? `完成于 ${formatDateTime(version.finishedAt)}`
    : `创建于 ${formatDateTime(version.createdAt)}`;

  return (
    <div className="space-y-3.5 rounded-2xl border border-border/75 bg-card p-4 shadow-2xs">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap items-center gap-2">
          <VideoStatusBadge status={version.status} />
          {version.active && <ActiveVideoBadge />}
        </div>

        <span
          title={`版本 ID: ${version.id}`}
          className="font-mono text-[13px] text-muted-foreground"
        >
          {specParts.join(" · ")}
        </span>
      </div>

      {version.variants.length > 0 && (
        <div className="flex flex-wrap items-center gap-2 text-[13px]">
          <span className="text-muted-foreground">清晰度</span>
          <div className="flex flex-wrap items-center gap-1.5">
            {version.variants.map((variant) => (
              <Badge
                key={variant.label}
                variant="secondary"
                className="font-mono text-xs"
                title={`${variant.width}×${variant.height} · 视频 ${variant.videoBitrateKbps}kbps / 音频 ${variant.audioBitrateKbps}kbps`}
              >
                {variant.label}
              </Badge>
            ))}
          </div>
        </div>
      )}

      {version.status === "FAILED" && version.errorMessage && (
        <Alert variant="destructive" className="py-2.5">
          <AlertCircle className="size-4" />
          <AlertDescription className="text-[13px] break-all">
            {version.errorMessage}
          </AlertDescription>
        </Alert>
      )}

      <div className="flex flex-wrap items-center justify-between gap-3 border-t border-border/55 pt-3">
        <div className="flex flex-wrap items-center gap-x-3 gap-y-1 font-mono text-xs text-muted-foreground">
          <span className="select-all text-foreground/75">#{version.id}</span>
          <span>{timeLabel}</span>
          {version.replacedAt && !version.active && (
            <span>替换于 {formatDateTime(version.replacedAt)}</span>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-1.5">
          {canPreview && (
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="h-8 px-3 text-[13px]"
              disabled={mutating}
              onClick={() => onPreview(version)}
            >
              <Play className="mr-1.5 size-3.5" />
              预览
            </Button>
          )}

          {canActivate && (
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="h-8 px-3 text-[13px]"
              disabled={mutating}
              onClick={() => onActivate(version)}
            >
              <CheckCircle2 className="mr-1.5 size-3.5" />
              设为生效
            </Button>
          )}

          {version.active && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="h-8 px-2.5 text-[13px] text-muted-foreground hover:text-foreground"
              disabled={mutating}
              onClick={onClearActive}
            >
              <Unlink className="mr-1.5 size-3.5" />
              解绑生效源
            </Button>
          )}

          {version.status === "FAILED" && (
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="h-8 px-3 text-[13px]"
              disabled={mutating || !canRetry}
              title={
                canRetry
                  ? undefined
                  : isUploading
                    ? "正在上传新视频，请先暂停或取消上传后再重试"
                    : "该分集已有视频正在转码中，请稍后重试"
              }
              onClick={() => onRetry(version)}
            >
              <RotateCcw className="mr-1.5 size-3.5" />
              重新转码
            </Button>
          )}

          {canDelete && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="h-8 px-2.5 text-[13px] text-destructive hover:bg-destructive/10 hover:text-destructive"
              disabled={mutating}
              onClick={() => onDelete(version)}
            >
              <Trash2 className="mr-1.5 size-3.5" />
              废弃
            </Button>
          )}
        </div>
      </div>
    </div>
  );
}
