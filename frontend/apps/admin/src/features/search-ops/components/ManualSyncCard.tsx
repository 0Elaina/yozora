import { useMutation } from "@tanstack/react-query";
import { MANUAL_SYNC_BATCH_LIMIT, type ManualSyncResult } from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { Textarea } from "@yozora/ui/components/textarea";
import { CheckCircle2, ClipboardPaste, Send, Trash2, X } from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
import { useState } from "react";
import { toast } from "sonner";
import { AnimeCombobox } from "@/components/AnimeCombobox";
import { adminQueryClient, adminSearchApi } from "@/lib/client";

const POSITIVE_ID_PATTERN = /^[1-9]\d*$/;

/** 手动按番剧选择或批量粘贴 ID 强制同步 ES 索引卡片 */
export function ManualSyncCard() {
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [pasteOpen, setPasteOpen] = useState(false);
  const [pasteText, setPasteText] = useState("");
  const [lastResult, setLastResult] = useState<ManualSyncResult | null>(null);

  const syncMutation = useMutation({
    mutationFn: (ids: string[]) => adminSearchApi.syncAnimes(ids),
    onSuccess(result) {
      setLastResult(result);
      setSelectedIds([]);
      toast.success(
        `同步完成：更新 ${result.upsertedCount} 部，移除 ${result.deletedCount} 部`,
      );
      return Promise.all([
        adminQueryClient.invalidateQueries({
          queryKey: ["admin", "search", "status"],
        }),
        adminQueryClient.invalidateQueries({ queryKey: ["admin", "rankings"] }),
      ]);
    },
  });

  const appendIds = (incoming: string[]) => {
    const existing = new Set(selectedIds);
    const added: string[] = [];
    for (const id of incoming) {
      if (!existing.has(id)) {
        existing.add(id);
        added.push(id);
      }
    }
    if (added.length === 0) {
      toast.info("所选番剧已在待同步队列中");
      return;
    }
    const next = [...selectedIds, ...added];
    if (next.length > MANUAL_SYNC_BATCH_LIMIT) {
      toast.warning(
        `单次手动同步最多 ${MANUAL_SYNC_BATCH_LIMIT} 部，已截断超出部分`,
      );
      setSelectedIds(next.slice(0, MANUAL_SYNC_BATCH_LIMIT));
      return;
    }
    setSelectedIds(next);
  };

  const handleParsePaste = () => {
    const tokens = pasteText
      .split(/[\s,，;；]+/)
      .map((item) => item.trim())
      .filter(Boolean);
    if (tokens.length === 0) return;

    const valid = tokens.filter((item) => POSITIVE_ID_PATTERN.test(item));
    const invalidCount = tokens.length - valid.length;
    if (valid.length === 0) {
      toast.error("未识别到有效的正整数番剧 ID");
      return;
    }
    if (invalidCount > 0) {
      toast.warning(`已跳过 ${invalidCount} 个无效 ID`);
    }
    appendIds(valid);
    setPasteText("");
    setPasteOpen(false);
  };

  return (
    <motion.section
      initial={{ opacity: 0, y: 8 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.24, delay: 0.04, ease: [0.22, 1, 0.36, 1] }}
      className="admin-card flex h-full flex-col space-y-4 rounded-2xl p-6"
    >
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="font-display text-base font-semibold">手动同步索引</h2>

        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={syncMutation.isPending}
          onClick={() => setPasteOpen((prev) => !prev)}
        >
          <ClipboardPaste className="mr-1.5 size-3.5" />
          {pasteOpen ? "收起粘贴" : "粘贴 ID"}
        </Button>
      </div>

      <div className="flex flex-wrap items-center gap-2.5">
        <AnimeCombobox
          placeholder="搜索番剧加入队列..."
          disabled={syncMutation.isPending}
          onChange={(animeId) => {
            if (animeId) appendIds([animeId]);
          }}
          className="min-w-52 flex-1"
        />

        <Button
          type="button"
          size="sm"
          className="h-9"
          disabled={selectedIds.length === 0 || syncMutation.isPending}
          onClick={() => syncMutation.mutate(selectedIds)}
        >
          <Send className="mr-1.5 size-3.5" />
          立即同步{selectedIds.length > 0 ? ` (${selectedIds.length})` : ""}
        </Button>

        {selectedIds.length > 0 && (
          <Button
            type="button"
            variant="ghost"
            size="sm"
            className="h-9 text-muted-foreground"
            disabled={syncMutation.isPending}
            onClick={() => setSelectedIds([])}
          >
            <Trash2 className="mr-1.5 size-3.5" />
            清空队列
          </Button>
        )}
      </div>

      <AnimatePresence initial={false}>
        {pasteOpen && (
          <motion.div
            initial={{ opacity: 0, height: 0 }}
            animate={{ opacity: 1, height: "auto" }}
            exit={{ opacity: 0, height: 0 }}
            transition={{ duration: 0.2 }}
            className="overflow-hidden"
          >
            <div className="space-y-2 rounded-lg border border-border/70 bg-muted/25 p-3">
              <Textarea
                value={pasteText}
                onChange={(event) => setPasteText(event.target.value)}
                disabled={syncMutation.isPending}
                placeholder="输入多个番剧雪花 ID，支持换行、空格或逗号分隔"
                rows={3}
                className="font-mono text-xs"
              />
              <div className="flex justify-end">
                <Button
                  type="button"
                  size="sm"
                  variant="secondary"
                  disabled={syncMutation.isPending || !pasteText.trim()}
                  onClick={handleParsePaste}
                >
                  解析并加入队列
                </Button>
              </div>
            </div>
          </motion.div>
        )}
      </AnimatePresence>

      {selectedIds.length > 0 ? (
        <div className="flex flex-1 flex-wrap content-start gap-1.5 rounded-xl border border-border/65 bg-muted/20 p-3">
          <AnimatePresence mode="popLayout">
            {selectedIds.map((id) => (
              <motion.div
                key={id}
                layout
                initial={{ opacity: 0, scale: 0.9 }}
                animate={{ opacity: 1, scale: 1 }}
                exit={{ opacity: 0, scale: 0.9 }}
                transition={{ duration: 0.14 }}
              >
                <Badge
                  variant="secondary"
                  className="gap-1 rounded-full py-1 pr-1.5 pl-2.5 font-mono text-xs"
                >
                  #{id}
                  <button
                    type="button"
                    aria-label={`移除番剧 ${id}`}
                    disabled={syncMutation.isPending}
                    onClick={() =>
                      setSelectedIds((prev) =>
                        prev.filter((item) => item !== id),
                      )
                    }
                    className="rounded-full p-0.5 text-muted-foreground hover:bg-background/80 hover:text-foreground disabled:pointer-events-none disabled:opacity-40"
                  >
                    <X className="size-3" />
                  </button>
                </Badge>
              </motion.div>
            ))}
          </AnimatePresence>
        </div>
      ) : (
        <div className="flex flex-1 items-center justify-center rounded-xl border border-dashed border-border/75 bg-muted/15 px-4 py-8 text-center text-[13px] text-muted-foreground">
          待同步队列为空，可搜索番剧或点击右上角粘贴 ID（单次最多{" "}
          {MANUAL_SYNC_BATCH_LIMIT} 部）
        </div>
      )}

      <AnimatePresence>
        {lastResult && (
          <motion.div
            initial={{ opacity: 0, y: 4 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0 }}
            className="flex flex-wrap items-center gap-3 rounded-lg border border-emerald-500/30 bg-emerald-500/8 px-3.5 py-2.5 text-xs"
          >
            <CheckCircle2 className="size-4 shrink-0 text-emerald-600 dark:text-emerald-400" />
            <span>
              最近同步结果：请求{" "}
              <strong className="font-mono">{lastResult.requestedCount}</strong>{" "}
              部 · 更新{" "}
              <strong className="font-mono">{lastResult.upsertedCount}</strong>{" "}
              部 · 移除{" "}
              <strong className="font-mono">{lastResult.deletedCount}</strong>{" "}
              部
            </span>
          </motion.div>
        )}
      </AnimatePresence>
    </motion.section>
  );
}
