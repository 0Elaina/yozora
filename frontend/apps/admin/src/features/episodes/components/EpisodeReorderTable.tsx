import {
  closestCenter,
  DndContext,
  type DragEndEvent,
  KeyboardSensor,
  PointerSensor,
  useSensor,
  useSensors,
} from "@dnd-kit/core";
import {
  arrayMove,
  SortableContext,
  sortableKeyboardCoordinates,
  useSortable,
  verticalListSortingStrategy,
} from "@dnd-kit/sortable";
import { CSS } from "@dnd-kit/utilities";
import { useMutation } from "@tanstack/react-query";
import {
  type AdminEpisodeListItem,
  EPISODE_REORDER_MAX,
  getErrorMessage,
  planEpisodeReorder,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@yozora/ui/components/table";
import { cn } from "@yozora/ui/lib/utils";
import {
  ArrowDown,
  ArrowUp,
  GripVertical,
  Loader2,
  RotateCcw,
  Save,
} from "lucide-react";
import { useMemo, useState } from "react";
import { toast } from "sonner";
import { PublishStatusBadge } from "@/features/animes/components/AnimeBadges";
import { adminEpisodeApi, adminQueryClient } from "@/lib/client";
import { EpisodeTypeBadge } from "./EpisodeBadges";

export interface EpisodeReorderTableProps {
  animeId: string;
  episodes: AdminEpisodeListItem[];
  onExit: () => void;
}

interface SortableEpisodeRowProps {
  episode: AdminEpisodeListItem;
  index: number;
  total: number;
  targetSortOrder: number;
  disabled: boolean;
  onMove: (from: number, to: number) => void;
}

function SortableEpisodeRow({
  episode,
  index,
  total,
  targetSortOrder,
  disabled,
  onMove,
}: SortableEpisodeRowProps) {
  const {
    attributes,
    listeners,
    setNodeRef,
    transform,
    transition,
    isDragging,
  } = useSortable({ id: episode.id, disabled });

  const style = {
    transform: CSS.Transform.toString(transform),
    transition,
  };

  const changed = episode.sortOrder !== targetSortOrder;

  return (
    <TableRow
      ref={setNodeRef}
      style={style}
      className={cn(
        isDragging && "relative z-10 bg-muted/90 shadow-md",
        changed && !isDragging && "bg-primary/[0.03]",
      )}
    >
      <TableCell className="w-12">
        <button
          type="button"
          aria-label={`拖拽调整分集 ${episode.episodeNumber} 顺序`}
          disabled={disabled}
          className="inline-flex size-8 cursor-grab items-center justify-center rounded-md text-muted-foreground hover:bg-muted hover:text-foreground active:cursor-grabbing disabled:pointer-events-none disabled:opacity-40"
          {...attributes}
          {...listeners}
        >
          <GripVertical className="size-4" />
        </button>
      </TableCell>
      <TableCell>
        <div className="flex items-center gap-2.5">
          <EpisodeTypeBadge type={episode.episodeType} />
          <div className="min-w-0">
            <p className="truncate text-sm font-medium text-foreground">
              <span className="mr-1.5 font-mono">
                第 {episode.episodeNumber} 集
              </span>
              {episode.title ?? ""}
            </p>
            {episode.originalTitle && (
              <p className="truncate text-xs text-muted-foreground">
                {episode.originalTitle}
              </p>
            )}
          </div>
        </div>
      </TableCell>
      <TableCell className="w-40 font-mono text-xs">
        {changed ? (
          <span className="text-primary">
            {episode.sortOrder} → {targetSortOrder}
          </span>
        ) : (
          <span className="text-muted-foreground">{episode.sortOrder}</span>
        )}
      </TableCell>
      <TableCell className="w-28">
        <PublishStatusBadge status={episode.publishStatus} />
      </TableCell>
      <TableCell className="w-28 text-right">
        <div className="inline-flex items-center gap-1">
          <Button
            type="button"
            variant="ghost"
            size="icon"
            className="size-8"
            aria-label="上移一位"
            disabled={disabled || index === 0}
            onClick={() => onMove(index, index - 1)}
          >
            <ArrowUp className="size-3.5" />
          </Button>
          <Button
            type="button"
            variant="ghost"
            size="icon"
            className="size-8"
            aria-label="下移一位"
            disabled={disabled || index === total - 1}
            onClick={() => onMove(index, index + 1)}
          >
            <ArrowDown className="size-3.5" />
          </Button>
        </div>
      </TableCell>
    </TableRow>
  );
}

/** 独立分集排序模式：基于 @dnd-kit/sortable 拖拽与上下微调，按需分批提交权重差量 */
export function EpisodeReorderTable({
  animeId,
  episodes,
  onExit,
}: EpisodeReorderTableProps) {
  const [draft, setDraft] = useState<AdminEpisodeListItem[]>(() => [
    ...episodes,
  ]);

  const sensors = useSensors(
    useSensor(PointerSensor, {
      activationConstraint: { distance: 4 },
    }),
    useSensor(KeyboardSensor, {
      coordinateGetter: sortableKeyboardCoordinates,
    }),
  );

  const reorderPlan = useMemo(
    () => planEpisodeReorder(episodes, draft),
    [episodes, draft],
  );
  const reorderDiff = reorderPlan.changes;

  const saveMutation = useMutation({
    meta: { silentError: true },
    mutationFn: async () => {
      if (reorderDiff.length === 0) return;
      let submittedBatches = 0;
      try {
        for (
          let offset = 0;
          offset < reorderDiff.length;
          offset += EPISODE_REORDER_MAX
        ) {
          const chunk = reorderDiff.slice(offset, offset + EPISODE_REORDER_MAX);
          await adminEpisodeApi.reorderEpisodes(animeId, chunk);
          submittedBatches += 1;
        }
      } catch (error) {
        if (submittedBatches > 0) {
          toast.error(
            `排序保存中途失败，前序调整可能已生效，已返回列表刷新：${getErrorMessage(error)}`,
          );
          onExit();
        } else {
          toast.error(getErrorMessage(error, "保存分集排序失败"));
        }
        throw error;
      }
    },
    onSuccess() {
      toast.success("分集排序已保存");
      onExit();
    },
    onSettled() {
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "episodes", "list", animeId],
      });
    },
  });

  const handleDragEnd = (event: DragEndEvent) => {
    const { active, over } = event;
    if (!over || active.id === over.id) return;
    setDraft((prev) => {
      const oldIndex = prev.findIndex((item) => item.id === active.id);
      const newIndex = prev.findIndex((item) => item.id === over.id);
      if (oldIndex < 0 || newIndex < 0) return prev;
      return arrayMove(prev, oldIndex, newIndex);
    });
  };

  const handleMove = (from: number, to: number) => {
    if (to < 0 || to >= draft.length) return;
    setDraft((prev) => arrayMove(prev, from, to));
  };

  const saving = saveMutation.isPending;

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-primary/25 bg-primary/[0.04] px-4 py-3">
        <div className="text-sm">
          <p className="font-medium text-foreground">
            正在调整全量分集顺序（共 {draft.length} 集）
          </p>
          <p className="mt-0.5 text-xs text-muted-foreground">
            {reorderDiff.length > 0
              ? `已有 ${reorderDiff.length} 项排序权重待保存（沿用原位置权重，仅局部调整必要项）`
              : "拖拽左侧手柄或点击右侧上下箭头调整顺序，完成后统一保存"}
          </p>
        </div>

        <div className="flex items-center gap-2">
          <Button
            type="button"
            variant="ghost"
            size="sm"
            disabled={saving || reorderDiff.length === 0}
            onClick={() => setDraft([...episodes])}
          >
            <RotateCcw className="mr-1.5 size-3.5" />
            还原
          </Button>
          <Button
            type="button"
            variant="outline"
            size="sm"
            disabled={saving}
            onClick={onExit}
          >
            取消
          </Button>
          <Button
            type="button"
            size="sm"
            disabled={saving || reorderDiff.length === 0}
            onClick={() => saveMutation.mutate()}
          >
            {saving ? (
              <Loader2 className="mr-1.5 size-3.5 animate-spin" />
            ) : (
              <Save className="mr-1.5 size-3.5" />
            )}
            保存排序
          </Button>
        </div>
      </div>

      <div className="overflow-hidden rounded-xl border border-border/80 bg-card">
        <DndContext
          sensors={sensors}
          collisionDetection={closestCenter}
          onDragEnd={handleDragEnd}
        >
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead className="w-12" />
                <TableHead>分集</TableHead>
                <TableHead className="w-40">排序权重</TableHead>
                <TableHead className="w-28">状态</TableHead>
                <TableHead className="w-28 text-right">微调</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              <SortableContext
                items={draft.map((item) => item.id)}
                strategy={verticalListSortingStrategy}
              >
                {draft.map((episode, index) => (
                  <SortableEpisodeRow
                    key={episode.id}
                    episode={episode}
                    index={index}
                    total={draft.length}
                    targetSortOrder={
                      reorderPlan.targetSortOrders[index] ?? episode.sortOrder
                    }
                    disabled={saving}
                    onMove={handleMove}
                  />
                ))}
              </SortableContext>
            </TableBody>
          </Table>
        </DndContext>
      </div>
    </div>
  );
}
