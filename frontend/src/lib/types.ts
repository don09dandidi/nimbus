export interface User {
  id: number;
  username: string;
  createdAt?: string;
  twoFactorEnabled: boolean;
  storageUsed: number;
  storageLimit: number;
}

// fișierele și folderele sunt afișate împreună; `key` e unic (file:12 / folder:5), `id` e id-ul din backend
export interface FileItem {
  key: string;
  id: number;
  name: string;
  type: 'file' | 'folder';
  size: number;
  contentType?: string;
  createdAt: string;
  parentId: number | null;
  deletedAt?: string | null;
}

export type Permission = 'READ' | 'WRITE';

export interface SharedByMe {
  id: number;
  fileId: number;
  name: string;
  size: number;
  contentType: string;
  sharedWith: string;
  permission: Permission;
  sharedAt: string;
}

export interface SharedWithMe {
  id: number;
  fileId: number;
  name: string;
  size: number;
  contentType: string;
  owner: string;
  permission: Permission;
  sharedAt: string;
}

export interface ShareLinkInfo {
  id: number;
  token: string;
  fileId: number;
  name: string;
  permission: Permission;
  expiresAt: string | null;
  expired: boolean;
  passwordProtected: boolean;
  downloads: number;
  createdAt: string | null;
}

export interface AppNotification {
  id: number;
  type: 'share' | 'security' | 'storage' | 'message' | string;
  text: string;
  createdAt: string;
  read: boolean;
}

export interface SessionInfo {
  id: number;
  createdAt: string;
  expiresAt: string;
  ip: string | null;
  userAgent: string | null;
  current: boolean;
}

export interface FileVersionInfo {
  version: number;
  size: number;
  contentType: string;
  createdAt: string;
  createdBy: string;
  current: boolean;
}

export interface CommentInfo {
  id: number;
  user: string;
  text: string;
  createdAt: string;
}

export interface Stats {
  storageUsed: number;
  storageLimit: number;
  fileCount: number;
  folderCount: number;
  trashCount: number;
  sharedByMe: number;
  sharedWithMe: number;
  byType: { type: string; count: number; bytes: number }[];
  dailyUploads: { date: string; count: number; bytes: number }[];
  recentFiles: { id: number; name: string; size: number; uploadedAt: string }[];
}

export interface SearchResult {
  id: number;
  originalFilename: string;
  fileSize: number;
  contentType: string;
  uploadedAt: string;
  folderId: number | null;
  match: 'name' | 'content';
}

export interface PublicLink {
  name: string;
  size: number;
  contentType: string;
  permission: Permission;
  passwordRequired: boolean;
  expiresAt: string | null;
}
