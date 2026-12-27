import {
  type CropPixelArea,
  exportCroppedImage,
} from "@yozora/ui/lib/crop-image";
import { Loader2, ZoomIn, ZoomOut } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import Cropper, { type Area, type Point } from "react-easy-crop";
import { Button } from "./button";
import {
  Dialog,
  DialogContent,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "./dialog";
import { Slider } from "./slider";

export interface ImageCropDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  file: File | null;
  title?: string;
  aspect?: number;
  cropShape?: "round" | "rect";
  maxDimension?: number;
  fileNameBase?: string;
  confirmLabel?: string;
  submitting?: boolean;
  disableCancel?: boolean;
  onCancel?: () => void;
  onConfirm: (croppedFile: File) => void | Promise<void>;
}

/** 跨端通用图片裁切弹窗（支持头像 1:1、封面 3:4、头图 16:9 及上传中取消） */
export function ImageCropDialog({
  open,
  onOpenChange,
  file,
  title = "裁切图片",
  aspect = 1,
  cropShape = "rect",
  maxDimension = 1024,
  fileNameBase = "cropped",
  confirmLabel = "确认",
  submitting = false,
  disableCancel = false,
  onCancel,
  onConfirm,
}: ImageCropDialogProps) {
  const [imageSrc, setImageSrc] = useState<string | null>(null);
  const [crop, setCrop] = useState<Point>({ x: 0, y: 0 });
  const [zoom, setZoom] = useState(1);
  const [croppedArea, setCroppedArea] = useState<CropPixelArea | null>(null);
  const [exporting, setExporting] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const cancelledRef = useRef(false);

  useEffect(() => {
    if (!file || !open) {
      setImageSrc(null);
      return;
    }
    cancelledRef.current = false;
    const url = URL.createObjectURL(file);
    setImageSrc(url);
    setCrop({ x: 0, y: 0 });
    setZoom(1);
    setCroppedArea(null);
    setErrorMessage(null);

    return () => {
      cancelledRef.current = true;
      URL.revokeObjectURL(url);
    };
  }, [file, open]);

  const busy = exporting || submitting;

  const handleCancel = () => {
    if (disableCancel) return;
    cancelledRef.current = true;
    onCancel?.();
    onOpenChange(false);
  };

  const handleCropComplete = (_area: Area, pixels: Area) => {
    setCroppedArea(pixels);
  };

  const handleConfirm = async () => {
    if (!imageSrc || !croppedArea || busy) return;
    cancelledRef.current = false;
    setExporting(true);
    setErrorMessage(null);
    try {
      const croppedFile = await exportCroppedImage(imageSrc, croppedArea, {
        fileNameBase,
        maxDimension,
      });
      if (cancelledRef.current) return;
      await onConfirm(croppedFile);
    } catch (error) {
      if (cancelledRef.current) return;
      setErrorMessage(
        error instanceof Error ? error.message : "图片处理失败，请重试",
      );
    } finally {
      setExporting(false);
    }
  };

  return (
    <Dialog
      open={open}
      onOpenChange={(nextOpen) => {
        if (!nextOpen) {
          handleCancel();
        } else {
          onOpenChange(true);
        }
      }}
    >
      <DialogContent
        className="sm:max-w-md"
        showCloseButton={!disableCancel}
        onEscapeKeyDown={(event) => {
          if (disableCancel) event.preventDefault();
        }}
        onInteractOutside={(event) => {
          if (disableCancel) event.preventDefault();
        }}
      >
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
        </DialogHeader>

        <div className="space-y-4">
          <div className="relative h-72 w-full overflow-hidden rounded-xl bg-muted">
            {imageSrc && (
              <Cropper
                image={imageSrc}
                crop={crop}
                zoom={zoom}
                aspect={aspect}
                cropShape={cropShape}
                showGrid={cropShape === "rect"}
                onCropChange={setCrop}
                onZoomChange={setZoom}
                onCropComplete={handleCropComplete}
              />
            )}
          </div>

          <div className="flex items-center gap-3 px-1">
            <ZoomOut className="size-4 shrink-0 text-muted-foreground" />
            <Slider
              min={1}
              max={3}
              step={0.05}
              value={[zoom]}
              onValueChange={(values) => {
                const next = values[0];
                if (next !== undefined) setZoom(next);
              }}
              aria-label="缩放比例"
              disabled={busy}
            />
            <ZoomIn className="size-4 shrink-0 text-muted-foreground" />
          </div>

          {errorMessage && (
            <p className="text-xs text-destructive">{errorMessage}</p>
          )}
        </div>

        <DialogFooter>
          <Button
            type="button"
            variant="outline"
            disabled={disableCancel}
            onClick={handleCancel}
          >
            取消
          </Button>
          <Button
            type="button"
            disabled={busy || !croppedArea}
            onClick={handleConfirm}
          >
            {busy && <Loader2 className="mr-2 size-4 animate-spin" />}
            {confirmLabel}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
