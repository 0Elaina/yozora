import { z } from "zod";

const CATEGORY_CODE_PATTERN = /^[a-z0-9-]+$/;
const SORT_ORDER_PATTERN = /^\d+$/;

export const SORT_ORDER_MAX = 99999;

const sortOrderFieldSchema = z
  .string()
  .trim()
  .refine(
    (value) =>
      value === "" ||
      (SORT_ORDER_PATTERN.test(value) && Number(value) <= SORT_ORDER_MAX),
    { message: `排序权重须为 0~${SORT_ORDER_MAX} 的整数` },
  );

/** 将表单排序权重文本转为整型值（留空默认 0） */
export function parseSortOrderInput(raw: string): number {
  const trimmed = raw.trim();
  if (!trimmed) return 0;
  return Number.parseInt(trimmed, 10);
}

export const categoryFormSchema = z.object({
  code: z
    .string()
    .trim()
    .min(1, "请输入分类编码")
    .max(32, "分类编码不能超过 32 个字符")
    .regex(CATEGORY_CODE_PATTERN, "编码仅支持小写字母、数字和连字符"),
  name: z
    .string()
    .trim()
    .min(1, "请输入分类名称")
    .max(32, "分类名称不能超过 32 个字符"),
  sortOrder: sortOrderFieldSchema,
});

export const tagFormSchema = z.object({
  name: z
    .string()
    .trim()
    .min(1, "请输入标签名称")
    .max(32, "标签名称不能超过 32 个字符"),
  featured: z.boolean(),
  sortOrder: sortOrderFieldSchema,
});

export type CategoryFormValues = z.infer<typeof categoryFormSchema>;
export type TagFormValues = z.infer<typeof tagFormSchema>;
