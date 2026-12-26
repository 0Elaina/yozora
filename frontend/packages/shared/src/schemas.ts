import dayjs from "dayjs";
import { z } from "zod";
import { USER_GENDERS } from "./user";

const USERNAME_PATTERN = /^[A-Za-z0-9_-]+$/;
const VISIBLE_ASCII_PATTERN = /^[\x21-\x7E]+$/;
const ISO_DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

export const usernameLoginSchema = z
  .string()
  .trim()
  .min(1, "请输入用户名")
  .max(64, "用户名长度不能超过 64 位");

export const usernameRegisterSchema = z
  .string()
  .trim()
  .min(3, "用户名至少 3 个字符")
  .max(40, "用户名不能超过 40 个字符")
  .regex(USERNAME_PATTERN, "用户名仅支持字母、数字、下划线和连字符");

export const passwordLoginSchema = z
  .string()
  .min(1, "请输入密码")
  .max(128, "密码长度不能超过 128 位");

export const passwordNewSchema = z
  .string()
  .min(8, "密码长度至少 8 位")
  .max(64, "密码长度不能超过 64 位")
  .regex(VISIBLE_ASCII_PATTERN, "密码仅支持可见英文、数字与符号，不能包含空格");

export const nicknameOptionalSchema = z
  .string()
  .trim()
  .max(48, "昵称不能超过 48 个字符")
  .optional()
  .transform((value) => (value && value.length > 0 ? value : undefined));

export const loginFormSchema = z.object({
  username: usernameLoginSchema,
  password: passwordLoginSchema,
});

export const registerFormSchema = z
  .object({
    username: usernameRegisterSchema,
    nickname: z.string().trim().max(48, "昵称不能超过 48 个字符").optional(),
    password: passwordNewSchema,
    confirmPassword: z.string().min(1, "请再次输入密码"),
  })
  .refine((data) => data.password === data.confirmPassword, {
    message: "两次输入的密码不一致",
    path: ["confirmPassword"],
  });

export const changePasswordFormSchema = z
  .object({
    currentPassword: passwordLoginSchema,
    newPassword: passwordNewSchema,
    confirmPassword: z.string().min(1, "请再次输入新密码"),
  })
  .refine((data) => data.newPassword !== data.currentPassword, {
    message: "新密码不能与当前密码相同",
    path: ["newPassword"],
  })
  .refine((data) => data.newPassword === data.confirmPassword, {
    message: "两次输入的新密码不一致",
    path: ["confirmPassword"],
  });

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

export type LoginFormValues = z.infer<typeof loginFormSchema>;
export type RegisterFormValues = z.infer<typeof registerFormSchema>;
export type ChangePasswordFormValues = z.infer<typeof changePasswordFormSchema>;
export type UserProfileFormValues = z.infer<typeof userProfileFormSchema>;
