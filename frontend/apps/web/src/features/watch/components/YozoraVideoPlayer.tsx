import {
  DANMAKU_CONTENT_MAX_LENGTH,
  formatDuration,
  getErrorMessage,
  type PublicDanmakuItem,
  type PublicEpisodePlaySource,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Button } from "@yozora/ui/components/button";
import { useTheme } from "@yozora/ui/components/theme-provider";
import Artplayer from "artplayer";
import artplayerPluginDanmuku, {
  type Result as DanmukuPluginResult,
} from "artplayer-plugin-danmuku";
import artplayerPluginHlsControl from "artplayer-plugin-hls-control";
import Hls from "hls.js";
import { AlertCircle, LogIn } from "lucide-react";
import {
  forwardRef,
  useEffect,
  useImperativeHandle,
  useRef,
  useState,
} from "react";
import { Link, useLocation } from "react-router";
import { toast } from "sonner";
import { webDanmakuApi } from "@/lib/client";
import {
  ARTPLAYER_DANMAKU_COLORS,
  artModeToDanmakuMode,
  normalizeDanmakuColor,
  toArtDanmu,
  validateDanmakuText,
} from "../lib/danmaku-mapper";

export interface YozoraVideoPlayerHandle {
  seekTo: (seconds: number) => void;
}

export interface YozoraVideoPlayerProps {
  playSource: PublicEpisodePlaySource;
  posterUrl?: string | null;
  danmakus: readonly PublicDanmakuItem[];
  isAuthenticated: boolean;
  initialResumeSeconds: number | null;
  onTimeTick?: (currentTimeSeconds: number) => void;
  onActivity?: (currentTimeSeconds: number) => void;
  onPause?: (currentTimeSeconds: number) => void;
  onSeeked?: (currentTimeSeconds: number) => void;
  onEnded?: (currentTimeSeconds: number) => void;
  onDanmakuSent?: (episodeId: string, created: PublicDanmakuItem) => void;
}

interface HlsLevelLike {
  height?: number;
  name?: string;
}

/** 基于 ArtPlayer + hls.js + 弹幕与多清晰度插件的影院级分集播放器 */
export const YozoraVideoPlayer = forwardRef<
  YozoraVideoPlayerHandle,
  YozoraVideoPlayerProps
>(function YozoraVideoPlayer(
  {
    playSource,
    posterUrl,
    danmakus,
    isAuthenticated,
    initialResumeSeconds,
    onTimeTick,
    onActivity,
    onPause,
    onSeeked,
    onEnded,
    onDanmakuSent,
  },
  ref,
) {
  const { resolvedTheme } = useTheme();
  const location = useLocation();

  const containerRef = useRef<HTMLDivElement | null>(null);
  const danmakuMountRef = useRef<HTMLDivElement | null>(null);
  const artRef = useRef<Artplayer | null>(null);
  const danmukuPluginRef = useRef<DanmukuPluginResult | null>(null);
  const [fatalError, setFatalError] = useState<string | null>(null);

  // 保存最新回调与配置引用，避免主题/登录/列表更新触发播放器实例重建
  const callbacksRef = useRef({
    onTimeTick,
    onActivity,
    onPause,
    onSeeked,
    onEnded,
    onDanmakuSent,
  });
  callbacksRef.current = {
    onTimeTick,
    onActivity,
    onPause,
    onSeeked,
    onEnded,
    onDanmakuSent,
  };

  const isAuthenticatedRef = useRef(isAuthenticated);
  isAuthenticatedRef.current = isAuthenticated;

  const resolvedThemeRef = useRef(resolvedTheme);
  resolvedThemeRef.current = resolvedTheme;

  const danmakusRef = useRef(danmakus);
  danmakusRef.current = danmakus;

  const variantsRef = useRef(playSource.variants);
  variantsRef.current = playSource.variants;

  const posterRef = useRef(posterUrl);
  posterRef.current = posterUrl;

  const isReadyRef = useRef(false);
  const appliedResumeRef = useRef(false);
  const isProgrammaticSeekRef = useRef(false);
  const pendingResumeRef = useRef<number | null>(initialResumeSeconds);
  const userInteractedBeforeResumeRef = useRef(false);
  const loadedDanmakuIdsRef = useRef<Set<string>>(new Set());
  const locallyEmittedIdsRef = useRef<Set<string>>(new Set());

  pendingResumeRef.current = initialResumeSeconds;

  useImperativeHandle(
    ref,
    () => ({
      seekTo(seconds: number) {
        const art = artRef.current;
        if (!art) return;
        const clamped = Math.max(0, seconds);
        userInteractedBeforeResumeRef.current = true;
        art.currentTime = clamped;
        callbacksRef.current.onActivity?.(clamped);
        callbacksRef.current.onSeeked?.(clamped);
      },
    }),
    [],
  );

  // 按分集与播放源初始化/销毁 ArtPlayer 实例
  useEffect(() => {
    const container = containerRef.current;
    const mountEl = danmakuMountRef.current;
    if (!container || !mountEl) return;

    setFatalError(null);
    isReadyRef.current = false;
    appliedResumeRef.current = false;
    userInteractedBeforeResumeRef.current = false;
    loadedDanmakuIdsRef.current = new Set(danmakusRef.current.map((d) => d.id));
    locallyEmittedIdsRef.current = new Set();

    const episodeId = playSource.episodeId;
    const hlsSupported = Hls.isSupported();
    const variantLabelByHeight = new Map<number, string>(
      variantsRef.current.map((variant) => [variant.height, variant.label]),
    );

    const danmukuPlugin = artplayerPluginDanmuku({
      danmuku: danmakusRef.current.map(toArtDanmu),
      mount: mountEl,
      emitter: isAuthenticatedRef.current,
      theme: resolvedThemeRef.current,
      maxLength: DANMAKU_CONTENT_MAX_LENGTH,
      lockTime: 2,
      speed: 6,
      margin: [10, "25%"],
      opacity: 0.9,
      fontSize: 24,
      antiOverlap: true,
      synchronousPlayback: true,
      heatmap: false,
      COLOR: ARTPLAYER_DANMAKU_COLORS,
      async beforeEmit(danmu) {
        if (!isAuthenticatedRef.current) {
          toast.info("请先登录后再发送弹幕");
          return false;
        }

        const validation = validateDanmakuText(danmu.text);
        if (!validation.ok) {
          toast.error(validation.message);
          return false;
        }

        const art = artRef.current;
        const rawTimeSec =
          typeof danmu.time === "number" && Number.isFinite(danmu.time)
            ? danmu.time
            : (art?.currentTime ?? 0);

        try {
          const created = await webDanmakuApi.sendDanmaku(episodeId, {
            timeMs: Math.max(0, Math.round(rawTimeSec * 1000)),
            mode: artModeToDanmakuMode(danmu.mode),
            color: normalizeDanmakuColor(danmu.color),
            content: validation.text,
          });
          callbacksRef.current.onDanmakuSent?.(episodeId, created);
          if (!art || art.isDestroy || artRef.current !== art) {
            return false;
          }
          locallyEmittedIdsRef.current.add(created.id);
          return true;
        } catch (error) {
          toast.error(getErrorMessage(error));
          return false;
        }
      },
    });

    const plugins: Array<(art: Artplayer) => unknown> = [danmukuPlugin];
    if (hlsSupported) {
      plugins.push(
        artplayerPluginHlsControl({
          quality: {
            control: true,
            setting: true,
            title: "清晰度",
            auto: "自动",
            getName(level) {
              const typed = level as HlsLevelLike;
              if (typed.height && variantLabelByHeight.has(typed.height)) {
                return variantLabelByHeight.get(typed.height) as string;
              }
              return typed.name || (typed.height ? `${typed.height}P` : "默认");
            },
          },
        }),
      );
    }

    const art = new Artplayer({
      container,
      url: playSource.masterPlaylistUrl,
      type: "m3u8",
      poster: posterRef.current ?? "",
      lang: "zh-cn",
      theme: "#818cf8",
      volume: 0.8,
      autoplay: false,
      pip: true,
      autoSize: false,
      autoMini: false,
      screenshot: false,
      setting: true,
      playbackRate: true,
      aspectRatio: true,
      fullscreen: true,
      fullscreenWeb: true,
      mutex: true,
      playsInline: true,
      hotkey: true,
      fastForward: true,
      plugins,
      customType: {
        m3u8(video, url, instance) {
          const prevHls = instance.hls as Hls | undefined;
          if (prevHls) {
            prevHls.destroy();
          }

          if (Hls.isSupported()) {
            const hls = new Hls({
              enableWorker: true,
              lowLatencyMode: false,
            });
            let recoveredMedia = false;

            hls.loadSource(url);
            hls.attachMedia(video);
            instance.hls = hls;

            hls.on(Hls.Events.ERROR, (_event, data) => {
              if (!data.fatal) return;
              if (data.type === Hls.ErrorTypes.MEDIA_ERROR && !recoveredMedia) {
                recoveredMedia = true;
                hls.recoverMediaError();
                return;
              }
              setFatalError("视频流加载失败，请刷新重试或切换其他分集");
            });

            instance.on("destroy", () => {
              hls.destroy();
            });
          } else if (video.canPlayType("application/vnd.apple.mpegurl")) {
            video.src = url;
          } else {
            setFatalError("当前浏览器不支持 HLS 视频播放");
          }
        },
      },
    });

    artRef.current = art;
    danmukuPluginRef.current =
      (art.plugins.artplayerPluginDanmuku as DanmukuPluginResult | undefined) ??
      null;

    const tryApplyInitialResume = () => {
      if (
        appliedResumeRef.current ||
        userInteractedBeforeResumeRef.current ||
        !isReadyRef.current
      ) {
        return;
      }
      const resumeSec = pendingResumeRef.current;
      if (resumeSec !== null && resumeSec > 0) {
        appliedResumeRef.current = true;
        isProgrammaticSeekRef.current = true;
        art.currentTime = resumeSec;
        art.notice.show = `已跳转至上次观看进度 ${formatDuration(resumeSec)}`;
        window.setTimeout(() => {
          isProgrammaticSeekRef.current = false;
        }, 300);
      }
    };

    art.on("ready", () => {
      isReadyRef.current = true;
      tryApplyInitialResume();
    });

    art.on("video:play", () => {
      callbacksRef.current.onActivity?.(art.currentTime);
    });

    art.on("video:timeupdate", () => {
      if (art.currentTime >= 3) {
        userInteractedBeforeResumeRef.current = true;
      }
      callbacksRef.current.onTimeTick?.(art.currentTime);
    });

    art.on("video:pause", () => {
      callbacksRef.current.onPause?.(art.currentTime);
    });

    art.on("seek", (targetTime) => {
      if (isProgrammaticSeekRef.current) {
        isProgrammaticSeekRef.current = false;
        return;
      }
      userInteractedBeforeResumeRef.current = true;
      callbacksRef.current.onActivity?.(targetTime);
      callbacksRef.current.onSeeked?.(targetTime);
    });

    art.on("video:ended", () => {
      callbacksRef.current.onEnded?.(art.currentTime);
    });

    return () => {
      artRef.current = null;
      danmukuPluginRef.current = null;
      isReadyRef.current = false;
      art.destroy(false);
    };
  }, [playSource.episodeId, playSource.masterPlaylistUrl]);

  // 断点接口晚于视频 ready 返回时补执行一次自动定位
  useEffect(() => {
    const art = artRef.current;
    if (
      !art ||
      !isReadyRef.current ||
      appliedResumeRef.current ||
      userInteractedBeforeResumeRef.current
    ) {
      return;
    }
    if (initialResumeSeconds !== null && initialResumeSeconds > 0) {
      appliedResumeRef.current = true;
      isProgrammaticSeekRef.current = true;
      art.currentTime = initialResumeSeconds;
      art.notice.show = `已跳转至上次观看进度 ${formatDuration(initialResumeSeconds)}`;
      window.setTimeout(() => {
        isProgrammaticSeekRef.current = false;
      }, 300);
    }
  }, [initialResumeSeconds]);

  // 主题或登录态变更时无损同步弹幕插件配置，不中断视频播放
  useEffect(() => {
    const plugin = danmukuPluginRef.current;
    if (!plugin) return;
    plugin.config({
      ...plugin.option,
      emitter: isAuthenticated,
      theme: resolvedTheme,
    });
  }, [isAuthenticated, resolvedTheme]);

  // 同步外部弹幕池变更（初始加载、账号切换、删除本人弹幕），本地刚发送的弹幕跳过全量重载以防清屏
  useEffect(() => {
    const plugin = danmukuPluginRef.current;
    if (!plugin) return;

    const prevIds = loadedDanmakuIdsRef.current;
    const nextIds = new Set(danmakus.map((item) => item.id));

    let hasRemoved = false;
    for (const id of prevIds) {
      if (!nextIds.has(id)) {
        hasRemoved = true;
        break;
      }
    }

    let hasExternalAddition = false;
    for (const id of nextIds) {
      if (!prevIds.has(id) && !locallyEmittedIdsRef.current.has(id)) {
        hasExternalAddition = true;
        break;
      }
    }

    loadedDanmakuIdsRef.current = nextIds;

    if (hasRemoved || hasExternalAddition) {
      void plugin.load(danmakus.map(toArtDanmu));
    }
  }, [danmakus]);

  const loginHref = `/login?redirect=${encodeURIComponent(`${location.pathname}${location.search}`)}`;

  return (
    <div className="overflow-hidden rounded-3xl border border-border/65 bg-card shadow-lg">
      <div className="relative aspect-video w-full bg-black">
        <div ref={containerRef} className="size-full" />

        {fatalError && (
          <div className="absolute inset-0 z-20 flex items-center justify-center bg-black/80 p-6 backdrop-blur-xs">
            <Alert variant="destructive" className="max-w-md bg-card">
              <AlertCircle className="size-4" />
              <AlertDescription>{fatalError}</AlertDescription>
            </Alert>
          </div>
        )}
      </div>

      {/* 插件原生弹幕控制/发射条挂载栏 */}
      <div className="flex flex-wrap items-center justify-between gap-3 border-t border-border/60 bg-background/85 px-4 py-2.5">
        <div className="flex min-w-0 flex-1 items-center gap-3">
          <div
            ref={danmakuMountRef}
            className="min-w-0 flex-1 [&_.artplayer-plugin-danmuku]:min-h-9"
          />
        </div>

        {!isAuthenticated && (
          <div className="flex shrink-0 items-center gap-2 text-xs text-muted-foreground">
            <span>登录后可发送弹幕</span>
            <Button
              asChild
              size="sm"
              variant="outline"
              className="h-8 rounded-full px-3 text-xs"
            >
              <Link to={loginHref}>
                <LogIn className="size-3.5" />
                去登录
              </Link>
            </Button>
          </div>
        )}
      </div>
    </div>
  );
});
