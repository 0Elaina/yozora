import { cn } from "@yozora/ui/lib/utils";
import { Film } from "lucide-react";
import { useState } from "react";

export interface ExternalCoverProps {
  src: string | null | undefined;
  alt: string;
  className?: string;
}

/** 外部数据源番剧封面（禁用 Referer 防热链拦截，加载失败时降级占位） */
export function ExternalCover({ src, alt, className }: ExternalCoverProps) {
  const [imageState, setImageState] = useState<{
    src: string | null | undefined;
    status: "loading" | "loaded" | "failed";
  }>({ src, status: "loading" });

  const status = imageState.src === src ? imageState.status : "loading";

  return (
    <div
      className={cn(
        "relative overflow-hidden rounded-lg bg-muted/70 ring-1 ring-border/50",
        className,
      )}
    >
      {src && status !== "failed" ? (
        <img
          src={src}
          alt={alt}
          loading="lazy"
          referrerPolicy="no-referrer"
          onLoad={() => setImageState({ src, status: "loaded" })}
          onError={() => setImageState({ src, status: "failed" })}
          className={cn(
            "size-full object-cover transition-opacity duration-300",
            status === "loaded" ? "opacity-100" : "opacity-0",
          )}
        />
      ) : (
        <div className="flex size-full items-center justify-center text-muted-foreground/50">
          <Film className="size-5" />
        </div>
      )}
    </div>
  );
}
