export interface CropPixelArea {
  x: number;
  y: number;
  width: number;
  height: number;
}

export interface ExportCroppedImageOptions {
  /** 导出文件名前缀（不含扩展名） */
  fileNameBase?: string;
  /** 导出图片长边最大像素上限 */
  maxDimension?: number;
  /** 有损格式压缩质量（0~1） */
  quality?: number;
}

function loadImage(src: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.onload = () => resolve(img);
    img.onerror = () => reject(new Error("图片加载失败，请重新选择"));
    img.src = src;
  });
}

function extensionForMime(mimeType: string): string {
  switch (mimeType) {
    case "image/webp":
      return "webp";
    case "image/png":
      return "png";
    default:
      return "jpg";
  }
}

function canvasToBlob(
  canvas: HTMLCanvasElement,
  mimeType: string,
  quality: number,
): Promise<Blob | null> {
  return new Promise((resolve) => {
    canvas.toBlob((blob) => resolve(blob), mimeType, quality);
  });
}

/** 按裁切像素区域导出图片 File，保证扩展名与真实 MIME 严格匹配 */
export async function exportCroppedImage(
  imageSrc: string,
  area: CropPixelArea,
  options?: ExportCroppedImageOptions,
): Promise<File> {
  const image = await loadImage(imageSrc);
  const maxDimension = options?.maxDimension ?? 1024;
  const quality = options?.quality ?? 0.9;

  const srcWidth = Math.max(1, Math.round(area.width));
  const srcHeight = Math.max(1, Math.round(area.height));
  const scale = Math.min(1, maxDimension / Math.max(srcWidth, srcHeight));

  const targetWidth = Math.max(1, Math.round(srcWidth * scale));
  const targetHeight = Math.max(1, Math.round(srcHeight * scale));

  const canvas = document.createElement("canvas");
  canvas.width = targetWidth;
  canvas.height = targetHeight;

  const ctx = canvas.getContext("2d");
  if (!ctx) {
    throw new Error("当前浏览器不支持图片裁切");
  }

  ctx.imageSmoothingEnabled = true;
  ctx.imageSmoothingQuality = "high";
  ctx.drawImage(
    image,
    area.x,
    area.y,
    area.width,
    area.height,
    0,
    0,
    targetWidth,
    targetHeight,
  );

  let blob = await canvasToBlob(canvas, "image/webp", quality);
  if (blob?.type !== "image/webp") {
    blob = await canvasToBlob(canvas, "image/jpeg", quality);
  }
  if (!blob) {
    throw new Error("图片导出失败，请重试");
  }

  const mimeType = blob.type || "image/jpeg";
  const baseName =
    options?.fileNameBase?.replace(/[^A-Za-z0-9_-]/g, "") || "image";
  const ext = extensionForMime(mimeType);
  return new File([blob], `${baseName}.${ext}`, { type: mimeType });
}
