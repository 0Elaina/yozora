import { describe, expect, it } from "vitest";
import {
  animeFormSchema,
  buildRangeBatchEpisodes,
  categoryFormSchema,
  computeEpisodeReorderDiff,
  episodeFormSchema,
  normalizeAnimeAliases,
  parseBatchEpisodeLines,
  parseBatchTagNames,
  parseOptionalIntInput,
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

describe("animeFormSchema", () => {
  const baseValid = {
    title: "葬送的芙莉莲",
    originalTitle: "葬送のフリーレン",
    aliases: ["Frieren"],
    summary: "精灵魔法使踏上重新认识人类的旅程。",
    categoryId: "1928374655123456001",
    tagIds: ["1928374655123456101"],
    studio: "MADHOUSE",
    region: "JAPAN" as const,
    releaseDate: "2023-09-29",
    releaseYear: "2023",
    releaseSeason: "AUTUMN" as const,
    broadcastWeekday: "FRIDAY" as const,
    totalEpisodes: "28",
    broadcastStatus: "FINISHED" as const,
  };

  it("接受完整合法番剧数据及未来首播日期，拒绝越界年份与集数", () => {
    expect(animeFormSchema.safeParse(baseValid).success).toBe(true);
    expect(
      animeFormSchema.safeParse({
        ...baseValid,
        releaseDate: "2028-04-01",
        releaseYear: "",
        totalEpisodes: "",
        region: "",
        releaseSeason: "",
        broadcastWeekday: "",
        broadcastStatus: "UPCOMING",
      }).success,
    ).toBe(true);

    expect(
      animeFormSchema.safeParse({ ...baseValid, releaseYear: "1899" }).success,
    ).toBe(false);
    expect(
      animeFormSchema.safeParse({ ...baseValid, totalEpisodes: "0" }).success,
    ).toBe(false);
    expect(
      animeFormSchema.safeParse({
        ...baseValid,
        tagIds: Array.from({ length: 21 }, (_, idx) => String(idx + 1)),
      }).success,
    ).toBe(false);

    expect(parseOptionalIntInput("")).toBeNull();
    expect(parseOptionalIntInput(" 24 ")).toBe(24);
    expect(
      normalizeAnimeAliases([" Frieren ", "Frieren", "", "芙莉莲"]),
    ).toEqual(["Frieren", "芙莉莲"]);
  });
});

describe("episode domain", () => {
  it("校验分集表单必填编号、长度、日期与排序权重", () => {
    expect(
      episodeFormSchema.safeParse({
        episodeType: "MAIN",
        episodeNumber: "1",
        title: "冒险的终点",
        originalTitle: "冒険の終わり",
        summary: "勇者一行凯旋王都。",
        airDate: "2023-09-29",
        sortOrder: "10",
      }).success,
    ).toBe(true);

    expect(
      episodeFormSchema.safeParse({
        episodeType: "SP",
        episodeNumber: "",
        title: "",
        originalTitle: "",
        summary: "",
        airDate: "",
        sortOrder: "",
      }).success,
    ).toBe(false);

    expect(
      episodeFormSchema.safeParse({
        episodeType: "PV",
        episodeNumber: "1",
        title: "",
        originalTitle: "",
        summary: "",
        airDate: "2023-02-30",
        sortOrder: "10",
      }).success,
    ).toBe(false);
  });

  it("按区间生成与按行解析批量分集并正确去重", () => {
    expect(
      buildRangeBatchEpisodes({
        episodeType: "MAIN",
        start: 1,
        end: 3,
        padTwoDigits: true,
        titleTemplate: "第 {n} 话",
      }),
    ).toEqual([
      { episodeType: "MAIN", episodeNumber: "01", title: "第 01 话" },
      { episodeType: "MAIN", episodeNumber: "02", title: "第 02 话" },
      { episodeType: "MAIN", episodeNumber: "03", title: "第 03 话" },
    ]);

    expect(
      buildRangeBatchEpisodes({ episodeType: "MAIN", start: 1, end: 101 }),
    ).toEqual([]);

    const parsed = parseBatchEpisodeLines(
      `1 | 冒险的终点\n2\t无需魔法的理由\n1 | 重复编号\nSP01\n${"x".repeat(17)} | 编号超长`,
      "MAIN",
    );
    expect(parsed.items).toEqual([
      { episodeType: "MAIN", episodeNumber: "1", title: "冒险的终点" },
      { episodeType: "MAIN", episodeNumber: "2", title: "无需魔法的理由" },
      { episodeType: "MAIN", episodeNumber: "SP01", title: null },
    ]);
    expect(parsed.duplicateCount).toBe(1);
    expect(parsed.invalidLines).toHaveLength(1);
  });

  it("仅计算权重实际变更的分集排序差量", () => {
    const diff = computeEpisodeReorderDiff([
      { id: "1", sortOrder: 10 },
      { id: "3", sortOrder: 30 },
      { id: "2", sortOrder: 20 },
    ]);
    expect(diff).toEqual([
      { episodeId: "3", sortOrder: 20 },
      { episodeId: "2", sortOrder: 30 },
    ]);
  });
});
