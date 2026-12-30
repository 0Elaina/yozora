import { z } from "zod";

const VISIBLE_ASCII_PATTERN = /^[\x21-\x7E]+$/;
const EMAIL_CODE_PATTERN = /^\d{6}$/;

export const usernameLoginSchema = z
  .string()
  .trim()
  .min(1, "请输入用户名")
  .max(64, "用户名长度不能超过 64 位");

export const loginIdentifierSchema = z
  .string()
  .trim()
  .min(1, "请输入邮箱或用户名")
  .max(255, "账号长度不能超过 255 位");

export const emailSchema = z
  .string()
  .trim()
  .min(1, "请输入邮箱")
  .max(255, "邮箱长度不能超过 255 位")
  .pipe(z.email("请输入正确的邮箱格式"));

export const emailCodeSchema = z
  .string()
  .trim()
  .regex(EMAIL_CODE_PATTERN, "请输入 6 位数字验证码");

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

export const webLoginFormSchema = z.object({
  identifier: loginIdentifierSchema,
  password: passwordLoginSchema,
});

export const emailCodeLoginFormSchema = z.object({
  email: emailSchema,
  code: emailCodeSchema,
});

export const registerFormSchema = z
  .object({
    email: emailSchema,
    code: emailCodeSchema,
    nickname: z.string().trim().max(48, "昵称不能超过 48 个字符").optional(),
    password: passwordNewSchema,
    confirmPassword: z.string().min(1, "请再次输入密码"),
  })
  .refine((data) => data.password === data.confirmPassword, {
    message: "两次输入的密码不一致",
    path: ["confirmPassword"],
  });

export const resetPasswordFormSchema = z
  .object({
    email: emailSchema,
    code: emailCodeSchema,
    newPassword: passwordNewSchema,
    confirmPassword: z.string().min(1, "请再次输入新密码"),
  })
  .refine((data) => data.newPassword === data.confirmPassword, {
    message: "两次输入的新密码不一致",
    path: ["confirmPassword"],
  });

export const updateEmailFormSchema = z.object({
  email: emailSchema,
  code: emailCodeSchema,
});

export const updateEmailWithPasswordFormSchema = z.object({
  currentPassword: passwordLoginSchema,
  email: emailSchema,
  code: emailCodeSchema,
});

export function createUpdateEmailFormSchema(requireCurrentPassword: boolean) {
  return z.object({
    currentPassword: requireCurrentPassword
      ? passwordLoginSchema
      : z.string().max(128, "当前密码长度不能超过 128 个字符"),
    verificationCode: requireCurrentPassword
      ? z.string().max(6, "安全验证码长度不能超过 6 位")
      : emailCodeSchema,
    email: emailSchema,
    code: emailCodeSchema,
  });
}

export const setInitialPasswordFormSchema = z
  .object({
    verificationCode: emailCodeSchema,
    newPassword: passwordNewSchema,
    confirmPassword: z.string().min(1, "请再次输入新密码"),
  })
  .refine((data) => data.newPassword === data.confirmPassword, {
    message: "两次输入的新密码不一致",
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

export type LoginFormValues = z.infer<typeof loginFormSchema>;
export type WebLoginFormValues = z.infer<typeof webLoginFormSchema>;
export type EmailCodeLoginFormValues = z.infer<typeof emailCodeLoginFormSchema>;
export type RegisterFormValues = z.infer<typeof registerFormSchema>;
export type ResetPasswordFormValues = z.infer<typeof resetPasswordFormSchema>;
export type UpdateEmailFormValues = z.infer<typeof updateEmailFormSchema>;
export type UpdateEmailWithPasswordFormValues = z.infer<
  typeof updateEmailWithPasswordFormSchema
>;
export type UpdateEmailSecurityFormValues = z.infer<
  ReturnType<typeof createUpdateEmailFormSchema>
>;
export type SetInitialPasswordFormValues = z.infer<
  typeof setInitialPasswordFormSchema
>;
export type ChangePasswordFormValues = z.infer<typeof changePasswordFormSchema>;
