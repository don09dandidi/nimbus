import type {
  User, FileItem, SharedByMe, SharedWithMe, ShareLinkInfo, AppNotification, SessionInfo,
  FileVersionInfo, CommentInfo, Stats, SearchResult, PublicLink, Permission,
} from './types';

// același origin ca backend-ul (build servit de Javalin, sau proxy vite în dev) => cookie-ul de sesiune funcționează
const API = '/api';

interface ApiFile {
  id: number;
  originalFilename: string;
  fileSize: number;
  contentType: string;
  uploadedAt: string;
  deletedAt?: string | null;
  folderId: number | null;
}
interface ApiFolder {
  id: number;
  name: string;
  parentId: number | null;
  createdAt: string;
  deletedAt?: string | null;
}

export class ApiError extends Error {
  status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

const fileToItem = (f: ApiFile): FileItem => ({
  key: `file:${f.id}`, id: f.id, name: f.originalFilename, type: 'file', size: f.fileSize,
  contentType: f.contentType || undefined, createdAt: f.uploadedAt, parentId: f.folderId ?? null, deletedAt: f.deletedAt ?? null,
});
const folderToItem = (f: ApiFolder): FileItem => ({
  key: `folder:${f.id}`, id: f.id, name: f.name, type: 'folder', size: 0,
  createdAt: f.createdAt, parentId: f.parentId ?? null, deletedAt: f.deletedAt ?? null,
});

async function errorFrom(res: Response): Promise<ApiError> {
  let msg = `Eroare HTTP ${res.status}`;
  try {
    const body = await res.json();
    if (body?.error) msg = String(body.error);
  } catch { /* răspuns fără JSON */ }
  if (res.status === 413 && msg.startsWith('Eroare HTTP')) msg = 'Fișierul este prea mare.';
  return new ApiError(res.status, msg);
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const res = await fetch(API + path, {
    credentials: 'same-origin',
    ...init,
    headers: {
      ...(init.body && !(init.body instanceof FormData) ? { 'Content-Type': 'application/json' } : {}),
      ...(init.headers || {}),
    },
  });
  if (!res.ok) throw await errorFrom(res);
  return res.json() as Promise<T>;
}

const post = <T>(path: string, body?: unknown) =>
  request<T>(path, { method: 'POST', body: body === undefined ? undefined : JSON.stringify(body) });
const put = <T>(path: string, body: unknown) => request<T>(path, { method: 'PUT', body: JSON.stringify(body) });
const del = <T>(path: string) => request<T>(path, { method: 'DELETE' });

// upload cu progres real (fetch nu expune progresul upload-ului; XMLHttpRequest da)
function uploadWithProgress<T>(path: string, form: FormData, onProgress?: (pct: number) => void): Promise<T> {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open('POST', API + path);
    xhr.withCredentials = true;
    xhr.upload.onprogress = (e) => {
      if (e.lengthComputable && onProgress) onProgress(Math.round((e.loaded / e.total) * 100));
    };
    xhr.onload = () => {
      let body: any = null;
      try { body = JSON.parse(xhr.responseText); } catch { /* ignore */ }
      if (xhr.status >= 200 && xhr.status < 300) resolve(body as T);
      else reject(new ApiError(xhr.status, body?.error || (xhr.status === 413 ? 'Fișierul este prea mare.' : `Eroare HTTP ${xhr.status}`)));
    };
    xhr.onerror = () => reject(new ApiError(0, 'Eroare de rețea'));
    xhr.send(form);
  });
}

function triggerDownload(url: string) {
  const a = document.createElement('a');
  a.href = url;
  a.rel = 'noopener';
  document.body.appendChild(a);
  a.click();
  a.remove();
}

export type LoginResult = { user: User } | { twoFactorRequired: true; challenge: string };

export const api = {
  // ----- cont -----
  me: () => request<User>('/me'),
  register: (username: string, password: string) => post<unknown>('/register', { username, password }),
  async login(username: string, password: string): Promise<LoginResult> {
    const r = await post<any>('/login', { username, password });
    if (r.twoFactorRequired) return { twoFactorRequired: true, challenge: r.challenge };
    return { user: await api.me() };
  },
  async loginTwoFactor(challenge: string, code: string): Promise<User> {
    await post('/login/2fa', { challenge, code });
    return api.me();
  },
  logout: () => post('/logout'),
  logoutAll: () => post('/logout-all'),
  changePassword: (currentPassword: string, newPassword: string) =>
    post<{ message: string }>('/change-password', { currentPassword, newPassword }),
  sessions: () => request<SessionInfo[]>('/sessions'),
  revokeSession: (id: number) => del(`/sessions/${id}`),
  twoFactorSetup: () => post<{ secret: string; otpauthUri: string }>('/2fa/setup'),
  twoFactorEnable: (code: string) => post('/2fa/enable', { code }),
  twoFactorDisable: (password: string, code: string) => post('/2fa/disable', { password, code }),

  // ----- fișiere + foldere -----
  async items(): Promise<FileItem[]> {
    const [folders, files] = await Promise.all([request<ApiFolder[]>('/folders'), request<ApiFile[]>('/files')]);
    return [...folders.map(folderToItem), ...files.map(fileToItem)];
  },
  async trash(): Promise<FileItem[]> {
    const t = await request<{ files: ApiFile[]; folders: ApiFolder[] }>('/trash');
    return [...t.folders.map(folderToItem), ...t.files.map(fileToItem)];
  },
  upload: (file: File, folderId: number | null, onProgress?: (pct: number) => void) => {
    const form = new FormData();
    form.append('file', file);
    if (folderId !== null) form.append('folderId', String(folderId));
    return uploadWithProgress<ApiFile>('/files', form, onProgress).then(fileToItem);
  },
  uploadVersion: (fileId: number, file: File, onProgress?: (pct: number) => void) => {
    const form = new FormData();
    form.append('file', file);
    return uploadWithProgress<{ version: number }>(`/files/${fileId}/versions`, form, onProgress);
  },
  createFolder: (name: string, parentId: number | null) => post('/folders', { name, parentId }),
  rename: (item: FileItem, name: string) =>
    put(item.type === 'folder' ? `/folders/${item.id}/rename` : `/files/${item.id}/rename`, { name }),
  moveFile: (fileId: number, folderId: number | null) => put(`/files/${fileId}/move`, { folderId }),
  toTrash: (item: FileItem) => del(item.type === 'folder' ? `/folders/${item.id}` : `/files/${item.id}`),
  restore: (item: FileItem) => post(item.type === 'folder' ? `/folders/${item.id}/restore` : `/files/${item.id}/restore`),
  deleteForever: (item: FileItem) =>
    del(item.type === 'folder' ? `/folders/${item.id}/permanent` : `/files/${item.id}/permanent`),
  download: (fileId: number) => triggerDownload(`${API}/files/${fileId}`),
  previewUrl: (fileId: number) => `${API}/files/${fileId}?inline=1`,
  async previewText(fileId: number): Promise<string> {
    const res = await fetch(`${API}/files/${fileId}?inline=1`, { credentials: 'same-origin' });
    if (!res.ok) throw await errorFrom(res);
    return res.text();
  },
  search: (q: string) => request<SearchResult[]>(`/search?q=${encodeURIComponent(q)}`),

  // ----- versiuni + comentarii -----
  versions: (fileId: number) => request<FileVersionInfo[]>(`/files/${fileId}/versions`),
  downloadVersion: (fileId: number, v: number) => triggerDownload(`${API}/files/${fileId}/versions/${v}`),
  restoreVersion: (fileId: number, v: number) => post(`/files/${fileId}/versions/${v}/restore`),
  comments: (fileId: number) => request<CommentInfo[]>(`/files/${fileId}/comments`),
  addComment: (fileId: number, text: string) => post<CommentInfo>(`/files/${fileId}/comments`, { text }),

  // ----- partajare -----
  share: (fileId: number, username: string, permission: Permission) => post('/shares', { fileId, username, permission }),
  sharedByMe: () => request<SharedByMe[]>('/shares/by-me'),
  sharedWithMe: () => request<SharedWithMe[]>('/shares/with-me'),
  revokeShare: (id: number) => del(`/shares/${id}`),
  createLink: (fileId: number, opts: { expiresInHours: number; password?: string; permission: Permission }) =>
    post<{ id: number; token: string; expiresAt: string }>(`/files/${fileId}/links`, opts),
  links: () => request<ShareLinkInfo[]>('/links'),
  revokeLink: (id: number) => del(`/links/${id}`),
  linkUrl: (token: string) => `${window.location.origin}/s/${token}`,

  // ----- acces public prin link -----
  publicLink: (token: string) => request<PublicLink>(`/public/links/${encodeURIComponent(token)}`),
  async publicDownload(token: string, password: string, filename: string): Promise<void> {
    const res = await fetch(`${API}/public/links/${encodeURIComponent(token)}/download`, {
      method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ password }),
    });
    if (!res.ok) throw await errorFrom(res);
    const url = URL.createObjectURL(await res.blob());
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 10_000);
  },
  publicUpload: (token: string, file: File, password: string, onProgress?: (pct: number) => void) => {
    const form = new FormData();
    form.append('file', file);
    form.append('password', password);
    return uploadWithProgress<{ version: number }>(`/public/links/${encodeURIComponent(token)}/upload`, form, onProgress);
  },

  // ----- notificări + statistici -----
  notifications: () => request<AppNotification[]>('/notifications'),
  readAll: () => post('/notifications/read-all'),
  readOne: (id: number) => post(`/notifications/${id}/read`),
  stats: () => request<Stats>('/stats'),
};

export default api;
