import type {
  ChangePasswordParams,
  OAuthAuthorizePayload,
  OAuthIdentity,
  OAuthProvider,
} from "../auth/api";
import { toOAuthProviderSlug } from "../auth/api";
import type { HttpClient } from "../core/http";
import type { PageParams, PageResult } from "../core/protocol";

export const USER_GENDERS = ["UNKNOWN", "MALE", "FEMALE", "OTHER"] as const;
export type UserGender = (typeof USER_GENDERS)[number];

export const USER_GENDER_LABELS: Record<UserGender, string> = {
  UNKNOWN: "保密",
  MALE: "男",
  FEMALE: "女",
  OTHER: "其他",
};

export const ACCOUNT_STATUSES = ["ACTIVE", "BANNED", "DISABLED"] as const;
export type AccountStatus = (typeof ACCOUNT_STATUSES)[number];
export type ManageableAccountStatus = "ACTIVE" | "BANNED";

export const ACCOUNT_STATUS_LABELS: Record<AccountStatus, string> = {
  ACTIVE: "正常",
  BANNED: "已封禁",
  DISABLED: "已停用",
};

export const ADMIN_BATCH_LIMIT = 100;

export interface UserProfile {
  id: string;
  username: string;
  email: string | null;
  nickname: string;
  avatarUrl: string | null;
  bio: string | null;
  gender: UserGender;
  birthday: string | null;
  hasPassword: boolean;
  createdAt: string;
}

export interface UpdateUserProfileParams {
  nickname: string;
  bio: string | null;
  gender: UserGender;
  birthday: string | null;
}

export interface SecurityReauthParams {
  currentPassword?: string;
  verificationCode?: string;
}

export interface UpdateEmailParams extends SecurityReauthParams {
  email: string;
  code: string;
}

export interface AuthSession {
  sessionId: string;
  userAgent: string | null;
  ipAddress: string | null;
  createdAt: string;
  expiresAt: string;
  current: boolean;
}

export interface AdminUserListItem {
  id: string;
  username: string;
  email: string | null;
  nickname: string;
  avatarUrl: string | null;
  status: AccountStatus;
  lastLoginAt: string | null;
  createdAt: string;
}

export interface AdminUserDetail extends AdminUserListItem {
  bio: string | null;
  gender: UserGender;
  birthday: string | null;
  oauthIdentities: OAuthIdentity[];
}

export interface AdminUserPageQuery extends PageParams {
  status?: AccountStatus;
  keyword?: string;
}

/** 将常见 User-Agent 提炼为简洁的浏览器与系统摘要 */
export function parseUserAgentSummary(ua: string | null | undefined): string {
  if (!ua?.trim()) return "未知设备";
  const text = ua.trim();

  let browser = "浏览器";
  if (/Edg\//i.test(text)) browser = "Edge";
  else if (/OPR\//i.test(text)) browser = "Opera";
  else if (/Firefox\//i.test(text)) browser = "Firefox";
  else if (/Chrome\//i.test(text) && !/Chromium/i.test(text))
    browser = "Chrome";
  else if (/Safari\//i.test(text) && !/Chrome/i.test(text)) browser = "Safari";
  else if (/curl\//i.test(text)) browser = "curl";

  let os = "";
  if (/Windows/i.test(text)) os = "Windows";
  else if (/iPhone|iPad|iOS/i.test(text)) os = "iOS";
  else if (/Android/i.test(text)) os = "Android";
  else if (/Macintosh|Mac OS X/i.test(text)) os = "macOS";
  else if (/Linux/i.test(text)) os = "Linux";

  return os ? `${browser} · ${os}` : browser;
}

/** 创建 C 端个人资料、头像、改密与活跃会话接口客户端 */
export function createWebUserApi(client: HttpClient) {
  return {
    getProfile(): Promise<UserProfile> {
      return client.get<UserProfile>("/users/me");
    },
    updateProfile(params: UpdateUserProfileParams): Promise<void> {
      return client.put<void>("/users/me", params);
    },
    updateAvatar(avatarFileId: string): Promise<void> {
      return client.put<void>("/users/me/avatar", { avatarFileId });
    },
    removeAvatar(): Promise<void> {
      return client.delete<void>("/users/me/avatar");
    },
    changePassword(params: ChangePasswordParams): Promise<void> {
      return client.put<void>("/users/me/password", params);
    },
    sendSecurityVerificationCode(): Promise<void> {
      return client.post<void>("/users/me/security/code", {});
    },
    sendBindEmailCode(email: string): Promise<void> {
      return client.post<void>("/users/me/email/code", { email });
    },
    updateEmail(params: UpdateEmailParams): Promise<void> {
      return client.put<void>("/users/me/email", params);
    },
    listOAuthIdentities(): Promise<OAuthIdentity[]> {
      return client.get<OAuthIdentity[]>("/users/me/oauth");
    },
    authorizeBindOAuth(
      provider: OAuthProvider,
      reauth?: SecurityReauthParams,
    ): Promise<OAuthAuthorizePayload> {
      return client.post<OAuthAuthorizePayload>(
        `/users/me/oauth/${toOAuthProviderSlug(provider)}/authorize`,
        reauth ?? {},
      );
    },
    completeBindOAuth(ticket: string): Promise<OAuthIdentity> {
      return client.post<OAuthIdentity>("/users/me/oauth/complete", { ticket });
    },
    unbindOAuth(
      provider: OAuthProvider,
      reauth?: SecurityReauthParams,
    ): Promise<void> {
      return client.post<void>(
        `/users/me/oauth/${toOAuthProviderSlug(provider)}/unbind`,
        reauth ?? {},
      );
    },
    listSessions(): Promise<AuthSession[]> {
      return client.get<AuthSession[]>("/auth/sessions");
    },
    revokeSession(sessionId: string): Promise<void> {
      return client.delete<void>(`/auth/sessions/${sessionId}`);
    },
  };
}

/** 创建管理端普通用户分页检索、详情与封禁治理接口客户端 */
export function createAdminUserApi(client: HttpClient) {
  return {
    pageUsers(
      query: AdminUserPageQuery,
    ): Promise<PageResult<AdminUserListItem>> {
      return client.get<PageResult<AdminUserListItem>>("/admin/users", {
        params: {
          page: query.page ?? 1,
          size: query.size ?? 20,
          ...(query.status ? { status: query.status } : {}),
          ...(query.keyword?.trim() ? { keyword: query.keyword.trim() } : {}),
        },
      });
    },
    getUserDetail(userId: string): Promise<AdminUserDetail> {
      return client.get<AdminUserDetail>(`/admin/users/${userId}`);
    },
    updateUserStatus(
      userId: string,
      status: ManageableAccountStatus,
    ): Promise<void> {
      return client.put<void>(`/admin/users/${userId}/status`, { status });
    },
    batchUpdateUserStatus(
      userIds: string[],
      status: ManageableAccountStatus,
    ): Promise<void> {
      return client.put<void>("/admin/users/batch-status", { userIds, status });
    },
  };
}
