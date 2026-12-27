import { describe, expect, it } from "vitest";
import { parseUserAgentSummary, userProfileFormSchema } from "../index";

describe("userProfileFormSchema", () => {
  it("允许合法资料与留空简介/生日", () => {
    const valid = userProfileFormSchema.safeParse({
      nickname: "夜空旅人",
      bio: "",
      gender: "FEMALE",
      birthday: "",
    });
    expect(valid.success).toBe(true);

    const withDate = userProfileFormSchema.safeParse({
      nickname: "夜空旅人",
      bio: "每季必追原创番",
      gender: "UNKNOWN",
      birthday: "2000-01-01",
    });
    expect(withDate.success).toBe(true);
  });

  it("拒绝未来日期与非法日历日期", () => {
    const future = userProfileFormSchema.safeParse({
      nickname: "夜空旅人",
      bio: "",
      gender: "UNKNOWN",
      birthday: "2099-01-01",
    });
    expect(future.success).toBe(false);

    const impossible = userProfileFormSchema.safeParse({
      nickname: "夜空旅人",
      bio: "",
      gender: "UNKNOWN",
      birthday: "2024-02-31",
    });
    expect(impossible.success).toBe(false);
  });
});

describe("parseUserAgentSummary", () => {
  it("提炼常见浏览器与操作系统摘要", () => {
    expect(
      parseUserAgentSummary(
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36",
      ),
    ).toBe("Chrome · Linux");
    expect(
      parseUserAgentSummary(
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Edg/131.0.0.0",
      ),
    ).toBe("Edge · Windows");
    expect(parseUserAgentSummary(null)).toBe("未知设备");
  });
});
