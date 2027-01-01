import { parseHighlightSegments } from "@yozora/shared";

export interface HighlightTextProps {
  fragment?: string | null;
  fallback: string;
  className?: string;
}

/** 安全渲染 ES 返回的 `<mark>` 高亮片段（纯 React 节点，零 innerHTML） */
export function HighlightText({
  fragment,
  fallback,
  className,
}: HighlightTextProps) {
  if (!fragment) {
    return <span className={className}>{fallback}</span>;
  }

  const segments = parseHighlightSegments(fragment);
  if (segments.length === 0) {
    return <span className={className}>{fallback}</span>;
  }

  let offset = 0;
  return (
    <span className={className}>
      {segments.map((seg) => {
        const key = `${offset}-${seg.highlighted ? "m" : "t"}`;
        offset += seg.text.length;
        return seg.highlighted ? (
          <mark
            key={key}
            className="rounded-xs bg-primary/20 px-0.5 text-primary dark:bg-primary/28"
          >
            {seg.text}
          </mark>
        ) : (
          <span key={key}>{seg.text}</span>
        );
      })}
    </span>
  );
}
