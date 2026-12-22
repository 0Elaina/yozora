import { describe, expect, it } from "vitest";
import { isSuccessApiCode, SUCCESS_API_CODE } from "./index";

describe("isSuccessApiCode", () => {
  it("仅在业务码为 SUCCESS 时返回 true", () => {
    expect(isSuccessApiCode(SUCCESS_API_CODE)).toBe(true);
    expect(isSuccessApiCode("UNAUTHORIZED")).toBe(false);
    expect(isSuccessApiCode(undefined)).toBe(false);
  });
});
