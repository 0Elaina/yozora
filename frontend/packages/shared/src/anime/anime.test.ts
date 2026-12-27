import { describe, expect, it } from "vitest";
import {
  categoryFormSchema,
  parseBatchTagNames,
  parseSortOrderInput,
  tagFormSchema,
} from "../index";

describe("categoryFormSchema", () => {
  it("校验分类编码字符集、名称非空与排序权重范围", () => {
    expect(
      categoryFormSchema.safeParse({
        code: "tv-anime",
        name: "TV动画",
        sortOrder: "10",
      }).success,
    ).toBe(true);

    expect(
      categoryFormSchema.safeParse({
        code: "TV_Anime",
        name: "TV动画",
        sortOrder: "10",
      }).success,
    ).toBe(false);

    expect(
      categoryFormSchema.safeParse({
        code: "ova",
        name: "OVA",
        sortOrder: "100000",
      }).success,
    ).toBe(false);

    expect(parseSortOrderInput("")).toBe(0);
    expect(parseSortOrderInput(" 25 ")).toBe(25);
  });
});

describe("tagFormSchema", () => {
  it("校验标签名称长度与推荐布尔值", () => {
    expect(
      tagFormSchema.safeParse({
        name: "日常",
        featured: true,
        sortOrder: "",
      }).success,
    ).toBe(true);

    expect(
      tagFormSchema.safeParse({
        name: "a".repeat(33),
        featured: false,
        sortOrder: "0",
      }).success,
    ).toBe(false);
  });
});

describe("parseBatchTagNames", () => {
  it("支持换行与中英文逗号拆分、大小写不敏感去重并标记超长项", () => {
    const longTag = "超".repeat(33);
    const parsed = parseBatchTagNames(
      `日常, 奇幻，\n  Sci-Fi\nsci-fi, 日常, , ${longTag}`,
    );

    expect(parsed.names).toEqual(["日常", "奇幻", "Sci-Fi", longTag]);
    expect(parsed.duplicateCount).toBe(2);
    expect(parsed.tooLongNames).toEqual([longTag]);
  });
});
