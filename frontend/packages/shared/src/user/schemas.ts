import dayjs from "dayjs";
import { z } from "zod";
import { USER_GENDERS } from "./api";

const ISO_DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

export const userProfileFormSchema = z.object({
  nickname: z
    .string()
    .trim()
    .min(1, "昵称不能为空")
    .max(48, "昵称不能超过 48 个字符"),
  bio: z.string().max(200, "简介不能超过 200 个字符"),
  gender: z.enum(USER_GENDERS),
  birthday: z.string().refine(
    (value) => {
      if (!value) return true;
      if (!ISO_DATE_PATTERN.test(value)) return false;
      const parsed = dayjs(value);
      return (
        parsed.isValid() &&
        parsed.format("YYYY-MM-DD") === value &&
        !parsed.isAfter(dayjs(), "day")
      );
    },
    { message: "生日格式无效或晚于当前日期" },
  ),
});

export type UserProfileFormValues = z.infer<typeof userProfileFormSchema>;
