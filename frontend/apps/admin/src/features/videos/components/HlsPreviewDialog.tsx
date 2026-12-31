import { type AdminEpisodeVideoVersion, formatDuration } from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@yozora/ui/components/dialog";
import Hls from "hls.js";
import { AlertCircle, Check, Copy } from "lucide-react";
import { useEffect, useState } from "react";
import { toast } from "sonner";

export interface HlsPreviewDialogProps {
  version: AdminEpisodeVideoVersion | null;
  episodeLabel: string;
  onClose: () => void;
}

const AUTO_QUALITY = "__AUTO__";

/** 管理端轻量 HLS 验片预览弹窗（基于 hls.js + 原生 video，支持切换多清晰度档位） */
export function HlsPreviewDialog({
  version,
  episodeLabel,
  onClose,
}: HlsPreviewDialogProps) {
  // 使用回调 ref 确保 Radix DialogPortal 挂载 video 元素后立即触发 HLS 绑定
  const [videoEl, setVideoEl] = useState<HTMLVideoElement | null>(null);
  const [selectedSource, setSelectedSource] = useState<string>(AUTO_QUALITY);
  const [playError, setPlayError] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);

  const activeUrl =
    selectedSource === AUTO_QUALITY
      ? (version?.masterPlaylistUrl ?? null)
      : selectedSource;

  useEffect(() => {
    if (!version || !activeUrl || !videoEl) return;

    setPlayError(null);
    let hls: Hls | null = null;

    if (Hls.isSupported()) {
      hls = new Hls({
        enableWorker: true,
        lowLatencyMode: false,
      });
      hls.loadSource(activeUrl);
      hls.attachMedia(videoEl);
      hls.on(Hls.Events.ERROR, (_event, data) => {
        if (data.fatal) {
          setPlayError(
            "HLS 播放加载失败，请确认公开对象存储可访问且 CORS 配置正常",
          );
        }
      });
    } else if (videoEl.canPlayType("application/vnd.apple.mpegurl")) {
      videoEl.src = activeUrl;
    } else {
      setPlayError("当前浏览器不支持 HLS 流媒体预览");
    }

    return () => {
      if (hls) {
        hls.destroy();
      }
      videoEl.pause();
      videoEl.removeAttribute("src");
      videoEl.load();
    };
  }, [activeUrl, version, videoEl]);

  const handleCopyMasterUrl = async () => {
    if (!version?.masterPlaylistUrl) return;
    try {
      await navigator.clipboard.writeText(version.masterPlaylistUrl);
      setCopied(true);
      toast.success("已复制主播放列表地址");
      window.setTimeout(() => setCopied(false), 2000);
    } catch {
      toast.error("复制失败，请手动复制");
    }
  };

  return (
    <Dialog
      open={Boolean(version)}
      onOpenChange={(open) => {
        if (!open) onClose();
      }}
    >
      <DialogContent className="sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle className="flex flex-wrap items-center gap-2">
            <span>HLS 视频预览</span>
            <Badge variant="secondary" className="font-mono text-xs">
              {episodeLabel}
            </Badge>
            {version?.sourceWidth && version?.sourceHeight && (
              <Badge variant="outline" className="font-mono text-xs">
                {version.sourceWidth}×{version.sourceHeight}
              </Badge>
            )}
            {version?.durationSeconds !== null &&
              version?.durationSeconds !== undefined && (
                <Badge variant="outline" className="font-mono text-xs">
                  {formatDuration(version.durationSeconds)}
                </Badge>
              )}
          </DialogTitle>
          <DialogDescription>
            验证转码画面、音轨与多清晰度分流切换是否正常
          </DialogDescription>
        </DialogHeader>

        <div className="space-y-4">
          <div className="overflow-hidden rounded-xl border border-border/75 bg-black">
            {/* biome-ignore lint/a11y/useMediaCaption: 管理端内部转码验片无字幕轨 */}
            <video
              ref={setVideoEl}
              controls
              playsInline
              className="aspect-video w-full bg-black"
            />
          </div>

          {playError && (
            <Alert variant="destructive">
              <AlertCircle className="size-4" />
              <AlertDescription>{playError}</AlertDescription>
            </Alert>
          )}

          {version && (
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div className="flex flex-wrap items-center gap-1.5">
                <span className="mr-1 text-xs text-muted-foreground">
                  清晰度档位:
                </span>
                <Button
                  type="button"
                  size="sm"
                  variant={
                    selectedSource === AUTO_QUALITY ? "default" : "outline"
                  }
                  className="h-7 px-2.5 text-xs"
                  onClick={() => setSelectedSource(AUTO_QUALITY)}
                >
                  自动（Master）
                </Button>
                {version.variants.map((variant) => (
                  <Button
                    key={variant.label}
                    type="button"
                    size="sm"
                    variant={
                      selectedSource === variant.playlistUrl
                        ? "default"
                        : "outline"
                    }
                    className="h-7 px-2.5 font-mono text-xs"
                    onClick={() => setSelectedSource(variant.playlistUrl)}
                  >
                    {variant.label}
                  </Button>
                ))}
              </div>

              {version.masterPlaylistUrl && (
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  className="h-7 text-xs"
                  onClick={() => void handleCopyMasterUrl()}
                >
                  {copied ? (
                    <Check className="mr-1.5 size-3.5 text-emerald-600" />
                  ) : (
                    <Copy className="mr-1.5 size-3.5" />
                  )}
                  {copied ? "已复制" : "复制 m3u8 地址"}
                </Button>
              )}
            </div>
          )}
        </div>
      </DialogContent>
    </Dialog>
  );
}
