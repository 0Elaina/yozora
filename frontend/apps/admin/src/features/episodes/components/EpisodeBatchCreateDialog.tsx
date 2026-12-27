import { useMutation } from "@tanstack/react-query";
import {
  type BatchCreateEpisodesResult,
  buildRangeBatchEpisodes,
  EPISODE_BATCH_MAX,
  EPISODE_NUMBER_MAX_LENGTH,
  EPISODE_TITLE_MAX_LENGTH,
  EPISODE_TYPE_LABELS,
  EPISODE_TYPES,
  type EpisodeType,
  parseBatchEpisodeLines,
  type SaveEpisodeParams,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@yozora/ui/components/dialog";
import { Input } from "@yozora/ui/components/input";
import { Label } from "@yozora/ui/components/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { Switch } from "@yozora/ui/components/switch";
import {
  Tabs,
  TabsContent,
  TabsList,
  TabsTrigger,
} from "@yozora/ui/components/tabs";
import { Textarea } from "@yozora/ui/components/textarea";
import { CheckCircle2, Loader2 } from "lucide-react";
import { type FormEvent, useEffect, useMemo, useState } from "react";
import { toast } from "sonner";
import { adminEpisodeApi, adminQueryClient } from "@/lib/client";

export interface EpisodeBatchCreateDialogProps {
  open: boolean;
  animeId: string;
  onOpenChange: (open: boolean) => void;
}

type BatchMode = "range" | "lines";

const POSITIVE_INT_PATTERN = /^\d+$/;

export function EpisodeBatchCreateDialog({
  open,
  animeId,
  onOpenChange,
}: EpisodeBatchCreateDialogProps) {
  const [mode, setMode] = useState<BatchMode>("range");
  const [episodeType, setEpisodeType] = useState<EpisodeType>("MAIN");
  const [startInput, setStartInput] = useState("1");
  const [endInput, setEndInput] = useState("12");
  const [padTwoDigits, setPadTwoDigits] = useState(false);
  const [titleTemplate, setTitleTemplate] = useState("");
  const [rawLines, setRawLines] = useState("");
  const [result, setResult] = useState<BatchCreateEpisodesResult | null>(null);

  useEffect(() => {
    if (!open) return;
    setMode("range");
    setEpisodeType("MAIN");
    setStartInput("1");
    setEndInput("12");
    setPadTwoDigits(false);
    setTitleTemplate("");
    setRawLines("");
    setResult(null);
  }, [open]);

  const rangeState = useMemo(() => {
    const startTrimmed = startInput.trim();
    const endTrimmed = endInput.trim();
    if (
      !POSITIVE_INT_PATTERN.test(startTrimmed) ||
      !POSITIVE_INT_PATTERN.test(endTrimmed)
    ) {
      return {
        items: [] as SaveEpisodeParams[],
        error: "请输入正整数起止集号",
      };
    }
    const start = Number.parseInt(startTrimmed, 10);
    const end = Number.parseInt(endTrimmed, 10);
    if (start < 1 || end < start) {
      return {
        items: [] as SaveEpisodeParams[],
        error: "结束集号须大于或等于起始集号（最小为 1）",
      };
    }
    if (end - start + 1 > EPISODE_BATCH_MAX) {
      return {
        items: [] as SaveEpisodeParams[],
        error: `单次最多批量创建 ${EPISODE_BATCH_MAX} 集`,
      };
    }
    return {
      items: buildRangeBatchEpisodes({
        episodeType,
        start,
        end,
        padTwoDigits,
        titleTemplate,
      }),
      error: null as string | null,
    };
  }, [episodeType, startInput, endInput, padTwoDigits, titleTemplate]);

  const parsedLines = useMemo(
    () => parseBatchEpisodeLines(rawLines, episodeType),
    [rawLines, episodeType],
  );

  const linesOverLimit = parsedLines.items.length > EPISODE_BATCH_MAX;
  const activeItems = mode === "range" ? rangeState.items : parsedLines.items;
  const canSubmit =
    mode === "range"
      ? rangeState.error === null && rangeState.items.length > 0
      : parsedLines.items.length > 0 &&
        !linesOverLimit &&
        parsedLines.invalidLines.length === 0;

  const batchMutation = useMutation({
    mutationFn: (items: SaveEpisodeParams[]) =>
      adminEpisodeApi.batchCreateEpisodes(animeId, items),
    onSuccess(data) {
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "episodes", "list", animeId],
      });
      if (data.skippedItems.length === 0) {
        toast.success(`已新增 ${data.createdCount} 集`);
        onOpenChange(false);
      } else {
        setResult(data);
        toast.success(
          `新增 ${data.createdCount} 集，跳过 ${data.skippedItems.length} 个已存在分集`,
        );
      }
    },
  });

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (!canSubmit || batchMutation.isPending) return;
    batchMutation.mutate(activeItems);
  };

  const firstPreview = rangeState.items[0];
  const lastPreview = rangeState.items[rangeState.items.length - 1];

  return (
    <Dialog
      open={open}
      onOpenChange={(nextOpen) => {
        if (!nextOpen && batchMutation.isPending) return;
        onOpenChange(nextOpen);
      }}
    >
      <DialogContent
        className="max-h-[85vh] overflow-y-auto sm:max-w-lg"
        showCloseButton={!batchMutation.isPending}
        onEscapeKeyDown={(event) => {
          if (batchMutation.isPending) event.preventDefault();
        }}
        onInteractOutside={(event) => {
          if (batchMutation.isPending) event.preventDefault();
        }}
      >
        <DialogHeader>
          <DialogTitle>批量新增分集</DialogTitle>
          <DialogDescription>
            单次最多 {EPISODE_BATCH_MAX} 集，新分集默认保存为草稿并按步长 +10
            顺延排序，已存在项自动跳过。
          </DialogDescription>
        </DialogHeader>

        {result ? (
          <div className="space-y-4">
            <div className="flex items-start gap-2.5 rounded-lg border border-border/80 bg-muted/40 p-3.5 text-sm">
              <CheckCircle2 className="mt-0.5 size-4 shrink-0 text-primary" />
              <div className="space-y-2">
                <p className="font-medium text-foreground">
                  已新增 {result.createdCount} 集，跳过{" "}
                  {result.skippedItems.length} 个已存在分集
                </p>
                <div className="flex max-h-48 flex-wrap gap-1.5 overflow-y-auto pr-1">
                  {result.skippedItems.map((item) => (
                    <Badge
                      key={`${item.episodeType}-${item.episodeNumber}`}
                      variant="secondary"
                    >
                      {EPISODE_TYPE_LABELS[item.episodeType]}{" "}
                      {item.episodeNumber}
                    </Badge>
                  ))}
                </div>
              </div>
            </div>
            <DialogFooter>
              <Button
                type="button"
                variant="outline"
                onClick={() => {
                  setResult(null);
                  setRawLines("");
                }}
              >
                继续新增
              </Button>
              <Button type="button" onClick={() => onOpenChange(false)}>
                完成
              </Button>
            </DialogFooter>
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="space-y-4" noValidate>
            <fieldset disabled={batchMutation.isPending} className="space-y-4">
              <div className="space-y-1.5">
                <Label htmlFor="batch-episode-type">分集类型</Label>
                <Select
                  value={episodeType}
                  disabled={batchMutation.isPending}
                  onValueChange={(value) =>
                    setEpisodeType(value as EpisodeType)
                  }
                >
                  <SelectTrigger id="batch-episode-type" className="w-full">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    {EPISODE_TYPES.map((item) => (
                      <SelectItem key={item} value={item}>
                        {EPISODE_TYPE_LABELS[item]}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <Tabs
                value={mode}
                onValueChange={(value) => setMode(value as BatchMode)}
              >
                <TabsList className="grid w-full grid-cols-2">
                  <TabsTrigger value="range">按序号区间生成</TabsTrigger>
                  <TabsTrigger value="lines">按行粘贴</TabsTrigger>
                </TabsList>

                <TabsContent value="range" className="mt-4 space-y-4">
                  <div className="grid gap-4 sm:grid-cols-2">
                    <div className="space-y-1.5">
                      <Label htmlFor="batch-start">起始集号</Label>
                      <Input
                        id="batch-start"
                        inputMode="numeric"
                        maxLength={5}
                        className="font-mono"
                        value={startInput}
                        onChange={(event) => setStartInput(event.target.value)}
                      />
                    </div>
                    <div className="space-y-1.5">
                      <Label htmlFor="batch-end">结束集号</Label>
                      <Input
                        id="batch-end"
                        inputMode="numeric"
                        maxLength={5}
                        className="font-mono"
                        value={endInput}
                        onChange={(event) => setEndInput(event.target.value)}
                      />
                    </div>
                  </div>

                  <div className="space-y-1.5">
                    <Label htmlFor="batch-title-template">
                      标题模板（可选）
                    </Label>
                    <Input
                      id="batch-title-template"
                      maxLength={EPISODE_TITLE_MAX_LENGTH}
                      placeholder="留空不设标题，或输入例如：第 {n} 话"
                      value={titleTemplate}
                      onChange={(event) => setTitleTemplate(event.target.value)}
                    />
                  </div>

                  <div className="flex items-center justify-between rounded-lg border border-border/70 px-3.5 py-2.5">
                    <div className="space-y-0.5">
                      <Label htmlFor="batch-pad-zero" className="text-sm">
                        个位编号补零
                      </Label>
                      <p className="text-xs text-muted-foreground">
                        开启后将 1~9 格式化为 01~09
                      </p>
                    </div>
                    <Switch
                      id="batch-pad-zero"
                      checked={padTwoDigits}
                      onCheckedChange={setPadTwoDigits}
                    />
                  </div>

                  {rangeState.error ? (
                    <p className="text-xs text-destructive">
                      {rangeState.error}
                    </p>
                  ) : (
                    firstPreview &&
                    lastPreview && (
                      <div className="rounded-lg bg-muted/45 px-3.5 py-2.5 text-xs text-muted-foreground">
                        将生成{" "}
                        <span className="font-medium text-foreground">
                          {rangeState.items.length}
                        </span>{" "}
                        集：
                        <span className="font-mono text-foreground">
                          {firstPreview.episodeNumber}
                        </span>
                        {firstPreview.title ? `（${firstPreview.title}）` : ""}
                        {rangeState.items.length > 1 && (
                          <>
                            {" "}
                            …{" "}
                            <span className="font-mono text-foreground">
                              {lastPreview.episodeNumber}
                            </span>
                            {lastPreview.title
                              ? `（${lastPreview.title}）`
                              : ""}
                          </>
                        )}
                      </div>
                    )
                  )}
                </TabsContent>

                <TabsContent value="lines" className="mt-4 space-y-2.5">
                  <div className="space-y-1.5">
                    <Label htmlFor="batch-episode-lines">分集清单</Label>
                    <Textarea
                      id="batch-episode-lines"
                      rows={7}
                      value={rawLines}
                      onChange={(event) => setRawLines(event.target.value)}
                      placeholder={
                        "每行一条，支持「编号」或「编号 | 中文标题」（也支持 Tab 分隔），例如：\n1 | 冒险的终点\n2 | 无需魔法的理由\n3"
                      }
                      className="max-h-56 overflow-y-auto font-mono text-xs"
                    />
                  </div>

                  <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-muted-foreground">
                    <span>
                      已识别 {parsedLines.items.length} 集
                      {parsedLines.duplicateCount > 0 &&
                        `（已去重 ${parsedLines.duplicateCount} 条）`}
                    </span>
                    <span>单次上限 {EPISODE_BATCH_MAX} 集</span>
                  </div>

                  {linesOverLimit && (
                    <p className="text-xs text-destructive">
                      超出单次最多 {EPISODE_BATCH_MAX} 集限制，请分批提交
                    </p>
                  )}

                  {parsedLines.invalidLines.length > 0 && (
                    <p className="text-xs text-destructive">
                      存在 {parsedLines.invalidLines.length} 行格式异常（编号须
                      1~
                      {EPISODE_NUMBER_MAX_LENGTH} 字符，标题最多{" "}
                      {EPISODE_TITLE_MAX_LENGTH} 字符），请修正后再提交
                    </p>
                  )}
                </TabsContent>
              </Tabs>
            </fieldset>

            <DialogFooter>
              <Button
                type="button"
                variant="outline"
                disabled={batchMutation.isPending}
                onClick={() => onOpenChange(false)}
              >
                取消
              </Button>
              <Button
                type="submit"
                disabled={!canSubmit || batchMutation.isPending}
              >
                {batchMutation.isPending && (
                  <Loader2 className="mr-2 size-4 animate-spin" />
                )}
                提交创建
                {canSubmit ? `（${activeItems.length} 集）` : ""}
              </Button>
            </DialogFooter>
          </form>
        )}
      </DialogContent>
    </Dialog>
  );
}
