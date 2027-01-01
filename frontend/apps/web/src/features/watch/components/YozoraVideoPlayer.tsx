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
  type Option as DanmukuOption,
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
import { Link, useLocation, useNavigate } from "react-router";
import { toast } from "sonner";
import { webAuthStore, webDanmakuApi } from "@/lib/client";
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
  isResumeResolved: boolean;
  autoPlay?: boolean;
  onPlayStart?: () => void;
  onTimeTick?: (currentTimeSeconds: number) => void;
  onActivity?: (currentTimeSeconds: number) => void;
  onPause?: (currentTimeSeconds: number) => void;
  onSeeked?: (currentTimeSeconds: number) => void;
  onEnded?: (currentTimeSeconds: number) => void;
  onDanmakuSent?: (
    episodeId: string,
    created: PublicDanmakuItem,
    senderAccountId: string,
  ) => void;
  onDanmakuSessionMismatch?: (episodeId: string) => void;
}

interface HlsLevelLike {
  height?: number;
  name?: string;
}

function buildDanmakuSignatures(list: readonly PublicDanmakuItem[]): string[] {
  return list.map((item) => `${item.id}:${item.mine ? 1 : 0}`);
}

function isSameStringList(
  left: readonly string[],
  right: readonly string[],
): boolean {
  if (left.length !== right.length) return false;
  for (let i = 0; i < left.length; i++) {
    if (left[i] !== right[i]) return false;
  }
  return true;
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
    isResumeResolved,
    autoPlay = false,
    onPlayStart,
    onTimeTick,
    onActivity,
    onPause,
    onSeeked,
    onEnded,
    onDanmakuSent,
    onDanmakuSessionMismatch,
  },
  ref,
) {
  const { resolvedTheme } = useTheme();
  const location = useLocation();
  const navigate = useNavigate();

  const loginHref = `/login?redirect=${encodeURIComponent(`${location.pathname}${location.search}`)}`;
  const loginHrefRef = useRef(loginHref);
  loginHrefRef.current = loginHref;
  const navigateRef = useRef(navigate);
  navigateRef.current = navigate;

  const containerRef = useRef<HTMLDivElement | null>(null);
  const danmakuMountRef = useRef<HTMLDivElement | null>(null);
  const artRef = useRef<Artplayer | null>(null);
  const danmukuPluginRef = useRef<DanmukuPluginResult | null>(null);
  const [fatalError, setFatalError] = useState<string | null>(null);

  // 保存最新回调与配置引用，避免主题/登录/列表更新触发播放器实例重建
  const callbacksRef = useRef({
    onPlayStart,
    onTimeTick,
    onActivity,
    onPause,
    onSeeked,
    onEnded,
    onDanmakuSent,
    onDanmakuSessionMismatch,
  });
  callbacksRef.current = {
    onPlayStart,
    onTimeTick,
    onActivity,
    onPause,
    onSeeked,
    onEnded,
    onDanmakuSent,
    onDanmakuSessionMismatch,
  };

  const resolvedThemeRef = useRef(resolvedTheme);
  resolvedThemeRef.current = resolvedTheme;

  const autoPlayRef = useRef(autoPlay);
  autoPlayRef.current = autoPlay;

  const isResumeResolvedRef = useRef(isResumeResolved);
  isResumeResolvedRef.current = isResumeResolved;

  const danmakusRef = useRef(danmakus);
  danmakusRef.current = danmakus;

  const variantsRef = useRef(playSource.variants);
  variantsRef.current = playSource.variants;

  const posterRef = useRef(posterUrl);
  posterRef.current = posterUrl;

  const isReadyRef = useRef(false);
  const resumeClosedRef = useRef(false);
  const autoPlayAttemptedRef = useRef(false);
  const pendingResumeRef = useRef<number | null>(initialResumeSeconds);
  const lastSyncedSignaturesRef = useRef<string[]>([]);
  const pendingLocalEmittedIdRef = useRef<string | null>(null);

  pendingResumeRef.current = initialResumeSeconds;

  // 统一收口初始断点恢复与连播自动起播（已开始播放或主动跳转后立即关闭初始定位窗口）
  const runInitialResumeAndAutoPlay = useRef((resumeSec: number | null) => {
    const art = artRef.current;
    if (!art || !isReadyRef.current) return;

    if (!resumeClosedRef.current && isResumeResolvedRef.current) {
      resumeClosedRef.current = true;
      if (resumeSec !== null && resumeSec > 0) {
        art.currentTime = resumeSec;
        art.notice.show = `已跳转至上次观看进度 ${formatDuration(resumeSec)}`;
      }
    }

    if (
      autoPlayRef.current &&
      !autoPlayAttemptedRef.current &&
      isResumeResolvedRef.current
    ) {
      autoPlayAttemptedRef.current = true;
      void art.play().catch(() => {
        // 浏览器策略禁止自动播放时保持就绪态，由用户手动点击播放
      });
    }
  });

  useImperativeHandle(
    ref,
    () => ({
      seekTo(seconds: number) {
        const art = artRef.current;
        if (!art) return;
        const clamped = Math.max(0, seconds);
        resumeClosedRef.current = true;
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

    // 切集复用组件时先清理外部弹幕挂载容器，避免残留旧控件
    mountEl.replaceChildren();
    setFatalError(null);
    isReadyRef.current = false;
    resumeClosedRef.current = false;
    autoPlayAttemptedRef.current = false;
    lastSyncedSignaturesRef.current = buildDanmakuSignatures(
      danmakusRef.current,
    );
    pendingLocalEmittedIdRef.current = null;

    const episodeId = playSource.episodeId;
    const hlsSupported = Hls.isSupported();
    const variantLabelByHeight = new Map<number, string>(
      variantsRef.current.map((variant) => [variant.height, variant.label]),
    );

    const danmukuPlugin = artplayerPluginDanmuku({
      danmuku: danmakusRef.current.map(toArtDanmu),
      mount: mountEl,
      emitter: true,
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
        const sessionAtSend = webAuthStore.getState();
        const senderAccountId = sessionAtSend.account?.id ?? null;
        const senderEpoch = sessionAtSend.sessionEpoch;

        if (sessionAtSend.status !== "authenticated" || !senderAccountId) {
          toast.info("请先登录后再发送弹幕", {
            action: {
              label: "去登录",
              onClick: () => navigateRef.current(loginHrefRef.current),
            },
          });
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

          const currentSession = webAuthStore.getState();
          const sameSession =
            currentSession.status === "authenticated" &&
            currentSession.account?.id === senderAccountId &&
            currentSession.sessionEpoch === senderEpoch;

          // 发送期间若退出或切换了账号，不写入当前账号/游客缓存，改为按当前身份重拉列表
          if (!sameSession) {
            callbacksRef.current.onDanmakuSessionMismatch?.(episodeId);
            return false;
          }

          if (!art || art.isDestroy || artRef.current !== art) {
            callbacksRef.current.onDanmakuSent?.(
              episodeId,
              created,
              senderAccountId,
            );
            return false;
          }

          pendingLocalEmittedIdRef.current = created.id;
          callbacksRef.current.onDanmakuSent?.(
            episodeId,
            created,
            senderAccountId,
          );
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
          // Artplayer 会延迟一帧触发 customType，StrictMode 下若实例已销毁则直接跳过以防泄漏 HLS
          if (instance.isDestroy || artRef.current !== instance) {
            return;
          }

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

    art.on("ready", () => {
      isReadyRef.current = true;
      runInitialResumeAndAutoPlay.current(pendingResumeRef.current);
    });

    art.on("video:play", () => {
      // 用户开始真实播放后立即关闭初始断点定位，防止本次播放心跳触发回跳
      resumeClosedRef.current = true;
      callbacksRef.current.onPlayStart?.();
      callbacksRef.current.onActivity?.(art.currentTime);
    });

    art.on("video:timeupdate", () => {
      callbacksRef.current.onTimeTick?.(art.currentTime);
    });

    art.on("video:pause", () => {
      callbacksRef.current.onPause?.(art.currentTime);
    });

    art.on("seek", (targetTime) => {
      resumeClosedRef.current = true;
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
      mountEl.replaceChildren();
    };
  }, [playSource.episodeId, playSource.masterPlaylistUrl]);

  // 断点查询晚于视频 ready 完成时执行一次定位（以及连播自动起播）
  useEffect(() => {
    if (isResumeResolved) {
      runInitialResumeAndAutoPlay.current(initialResumeSeconds);
    }
  }, [isResumeResolved, initialResumeSeconds]);

  // 仅向插件传入主题变更键，避免展开 plugin.option 时序列化 mount DOM 节点触发循环引用异常
  useEffect(() => {
    const plugin = danmukuPluginRef.current;
    if (!plugin) return;
    plugin.config({
      theme: resolvedTheme,
    } as DanmukuOption);
  }, [resolvedTheme]);

  // 同步弹幕输入框提示文案（普通态、网页全屏与真全屏均保留完整输入框）
  useEffect(() => {
    if (!playSource.episodeId || !playSource.masterPlaylistUrl) return;
    const art = artRef.current;
    const inputEl =
      danmakuMountRef.current?.querySelector<HTMLInputElement>(".apd-input") ??
      art?.template.$player.querySelector<HTMLInputElement>(".apd-input");
    if (inputEl) {
      inputEl.placeholder = isAuthenticated
        ? "发一条弹幕..."
        : "登录后可发送弹幕...";
    }
  }, [isAuthenticated, playSource.episodeId, playSource.masterPlaylistUrl]);

  // 按最新查询结果全量替换弹幕池（config({ danmuku }) + 无参 load() 才会清空旧队列）
  useEffect(() => {
    const plugin = danmukuPluginRef.current;
    if (!plugin) return;

    const prevSignatures = lastSyncedSignaturesRef.current;
    const nextSignatures = buildDanmakuSignatures(danmakus);
    if (isSameStringList(prevSignatures, nextSignatures)) {
      return;
    }

    const pendingLocalId = pendingLocalEmittedIdRef.current;
    pendingLocalEmittedIdRef.current = null;
    lastSyncedSignaturesRef.current = nextSignatures;

    // 仅新增刚刚由 beforeEmit 在画布飘出的单条本地弹幕时跳过全量清屏重载
    if (
      pendingLocalId &&
      nextSignatures.length === prevSignatures.length + 1 &&
      isSameStringList(
        prevSignatures,
        nextSignatures.filter((sig) => !sig.startsWith(`${pendingLocalId}:`)),
      )
    ) {
      return;
    }

    plugin.config({
      danmuku: danmakus.map(toArtDanmu),
    } as DanmukuOption);
    void plugin.load();
  }, [danmakus]);

  return (
    <div className="yozora-liquid-glass rounded-3xl shadow-lg">
      {/* 仅对视频画面层裁剪圆角，避免弹幕设置与样式弹出层被外层 overflow-hidden 裁切 */}
      <div className="relative aspect-video w-full overflow-hidden rounded-t-3xl bg-black">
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

      {/* 统一完整的底部弹幕控制与发送栏（普通态、网页全屏与真全屏均保留完整输入框） */}
      <div className="flex flex-wrap items-center gap-3 rounded-b-3xl border-t border-border/55 bg-background/70 px-4 py-2.5 sm:flex-nowrap">
        <span className="hidden shrink-0 font-mono text-xs text-muted-foreground sm:inline">
          已装填 {danmakus.length} 条弹幕
        </span>

        <div
          ref={danmakuMountRef}
          className="min-w-0 flex-1 [&_.artplayer-plugin-danmuku]:h-9 [&_.artplayer-plugin-danmuku]:justify-start [&_.artplayer-plugin-danmuku]:gap-2.5 [&_.apd-emitter]:rounded-full [&_.apd-emitter]:border [&_.apd-emitter]:border-border/65 [&_.apd-emitter]:bg-foreground/[0.06] [&_.apd-input]:px-3 [&_.apd-input]:text-xs [&_.apd-send]:rounded-r-full [&_.apd-send]:bg-primary [&_.apd-send]:px-4 [&_.apd-send]:font-medium [&_.apd-send]:text-primary-foreground dark:[&_.apd-emitter]:bg-white/[0.07]"
        />

        {!isAuthenticated && (
          <Button
            asChild
            size="sm"
            variant="outline"
            className="h-8 shrink-0 rounded-full px-3 text-xs"
          >
            <Link to={loginHref}>
              <LogIn className="size-3.5" />
              去登录
            </Link>
          </Button>
        )}
      </div>
    </div>
  );
});
