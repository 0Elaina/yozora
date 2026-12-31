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

  return (
    <div className="space-y-3 rounded-xl border border-border/75 bg-card/80 p-4">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div className="flex flex-wrap items-center gap-1.5">
          <VideoStatusBadge status={version.status} />
          {version.active && <ActiveVideoBadge />}
          <Badge variant="secondary" className="font-mono text-[11px]">
            第 {version.attemptCount} 次尝试
          </Badge>
          {version.sourceWidth && version.sourceHeight && (
            <Badge variant="outline" className="font-mono text-[11px]">
              {version.sourceWidth}×{version.sourceHeight}
            </Badge>
          )}
          {version.durationSeconds !== null && (
            <Badge variant="outline" className="font-mono text-[11px]">
              {formatDuration(version.durationSeconds)}
            </Badge>
          )}
        </div>

        <span className="font-mono text-[11px] text-muted-foreground">
          #{version.id}
        </span>
      </div>

      {version.variants.length > 0 && (
        <div className="flex flex-wrap items-center gap-1.5">
          <span className="text-xs text-muted-foreground">清晰度档位:</span>
          {version.variants.map((variant) => (
            <Badge
              key={variant.label}
              variant="secondary"
              className="font-mono text-[11px]"
              title={`${variant.width}×${variant.height} · 视频 ${variant.videoBitrateKbps}kbps / 音频 ${variant.audioBitrateKbps}kbps`}
            >
              {variant.label}
            </Badge>
          ))}
        </div>
      )}

      {version.status === "FAILED" && version.errorMessage && (
        <Alert variant="destructive" className="py-2.5">
          <AlertCircle className="size-4" />
          <AlertDescription className="text-xs break-all">
            {version.errorMessage}
          </AlertDescription>
        </Alert>
      )}

      <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border/60 pt-2.5 text-xs text-muted-foreground">
        <div className="flex flex-wrap items-center gap-x-3 gap-y-1 font-mono">
          <span>创建: {formatDateTime(version.createdAt)}</span>
          {version.finishedAt && (
            <span>完成: {formatDateTime(version.finishedAt)}</span>
          )}
          {version.replacedAt && !version.active && (
            <span>替换: {formatDateTime(version.replacedAt)}</span>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-1.5">
          {canPreview && (
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="h-7 px-2.5 text-xs"
              disabled={mutating}
              onClick={() => onPreview(version)}
            >
              <Play className="mr-1 size-3" />
              预览
            </Button>
          )}

          {canActivate && (
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="h-7 px-2.5 text-xs"
              disabled={mutating}
              onClick={() => onActivate(version)}
            >
              <CheckCircle2 className="mr-1 size-3" />
              设为生效
            </Button>
          )}

          {version.active && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="h-7 px-2.5 text-xs text-muted-foreground"
              disabled={mutating}
              onClick={onClearActive}
            >
              <Unlink className="mr-1 size-3" />
              解绑生效源
            </Button>
          )}

          {version.status === "FAILED" && (
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="h-7 px-2.5 text-xs"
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
              <RotateCcw className="mr-1 size-3" />
              重新转码
            </Button>
          )}

          {canDelete && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="h-7 px-2.5 text-xs text-destructive hover:text-destructive"
              disabled={mutating}
              onClick={() => onDelete(version)}
            >
              <Trash2 className="mr-1 size-3" />
              废弃
            </Button>
          )}
        </div>
      </div>
    </div>
  );
}
