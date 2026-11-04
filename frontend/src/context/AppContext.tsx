import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react';
import type { User, FileItem, AppNotification } from '../lib/types';
import { api } from '../lib/apiClient';

export interface Toast {
  id: number;
  text: string;
  kind: 'success' | 'error';
}

export interface UploadTask {
  id: number;
  name: string;
  progress: number;
  status: 'uploading' | 'done' | 'error';
  error?: string;
}

interface AppContextType {
  user: User | null;
  isLoading: boolean;
  items: FileItem[];
  trash: FileItem[];
  notifications: AppNotification[];
  unread: number;
  toasts: Toast[];
  uploads: UploadTask[];
  darkMode: boolean;
  setDarkMode: (v: boolean) => void;
  setUser: (u: User | null) => void;
  refreshUser: () => Promise<void>;
  refreshFiles: () => Promise<void>;
  refreshTrash: () => Promise<void>;
  refreshNotifications: () => Promise<void>;
  logout: () => Promise<void>;
  notify: (text: string, kind?: Toast['kind']) => void;
  uploadFiles: (files: File[], folderId: number | null) => Promise<void>;
  dismissUpload: (id: number) => void;
  run: (fn: () => Promise<unknown>, success?: string) => Promise<boolean>;
}

const AppContext = createContext<AppContextType | undefined>(undefined);

const THEME_KEY = 'cloudestorage-theme';

function readTheme(): boolean {
  try {
    return localStorage.getItem(THEME_KEY) === 'dark';
  } catch {
    return false;
  }
}

let seq = 1;

export function AppProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [items, setItems] = useState<FileItem[]>([]);
  const [trash, setTrash] = useState<FileItem[]>([]);
  const [notifications, setNotifications] = useState<AppNotification[]>([]);
  const [toasts, setToasts] = useState<Toast[]>([]);
  const [uploads, setUploads] = useState<UploadTask[]>([]);
  const [darkMode, setDarkModeState] = useState<boolean>(readTheme);

  useEffect(() => {
    document.documentElement.classList.toggle('dark', darkMode);
  }, [darkMode]);

  const setDarkMode = (v: boolean) => {
    setDarkModeState(v);
    try { localStorage.setItem(THEME_KEY, v ? 'dark' : 'light'); } catch { /* stocare indisponibilă */ }
  };

  const notify = useCallback((text: string, kind: Toast['kind'] = 'success') => {
    const id = seq++;
    setToasts(t => [...t, { id, text, kind }]);
    setTimeout(() => setToasts(t => t.filter(x => x.id !== id)), 4000);
  }, []);

  const refreshUser = useCallback(async () => {
    try { setUser(await api.me()); } catch { setUser(null); }
  }, []);

  const refreshFiles = useCallback(async () => {
    try { setItems(await api.items()); } catch (e) { console.error(e); }
  }, []);

  const refreshTrash = useCallback(async () => {
    try { setTrash(await api.trash()); } catch (e) { console.error(e); }
  }, []);

  const refreshNotifications = useCallback(async () => {
    try { setNotifications(await api.notifications()); } catch { /* sesiune expirată */ }
  }, []);

  useEffect(() => {
    (async () => {
      await refreshUser();
      setIsLoading(false);
    })();
  }, [refreshUser]);

  useEffect(() => {
    if (!user) return;
    refreshFiles();
    refreshNotifications();
    const t = setInterval(refreshNotifications, 30_000);
    return () => clearInterval(t);
  }, [user?.id]); // eslint-disable-line react-hooks/exhaustive-deps

  const logout = async () => {
    try { await api.logout(); } catch { /* ignorat */ }
    setUser(null);
    setItems([]);
    setTrash([]);
    setNotifications([]);
  };

  // execută o acțiune cu mesaj de succes / eroare afișat ca toast
  const run = async (fn: () => Promise<unknown>, success?: string) => {
    try {
      await fn();
      if (success) notify(success);
      return true;
    } catch (e) {
      notify(e instanceof Error ? e.message : 'Eroare', 'error');
      return false;
    }
  };

  const uploadFiles = async (files: File[], folderId: number | null) => {
    for (const file of files) {
      const id = seq++;
      setUploads(u => [...u, { id, name: file.name, progress: 0, status: 'uploading' }]);
      try {
        await api.upload(file, folderId, pct =>
          setUploads(u => u.map(x => (x.id === id ? { ...x, progress: pct } : x))));
        setUploads(u => u.map(x => (x.id === id ? { ...x, progress: 100, status: 'done' } : x)));
        setTimeout(() => setUploads(u => u.filter(x => x.id !== id)), 3000);
      } catch (e) {
        setUploads(u => u.map(x => (x.id === id ? { ...x, status: 'error', error: e instanceof Error ? e.message : 'Eroare' } : x)));
      }
    }
    await Promise.all([refreshFiles(), refreshUser(), refreshNotifications()]);
  };

  const dismissUpload = (id: number) => setUploads(u => u.filter(x => x.id !== id));

  const unread = notifications.filter(n => !n.read).length;

  return (
    <AppContext.Provider value={{
      user, isLoading, items, trash, notifications, unread, toasts, uploads, darkMode, setDarkMode,
      setUser, refreshUser, refreshFiles, refreshTrash, refreshNotifications, logout, notify, uploadFiles,
      dismissUpload, run,
    }}>
      {children}
    </AppContext.Provider>
  );
}

export function useApp() {
  const ctx = useContext(AppContext);
  if (!ctx) throw new Error('useApp trebuie folosit în interiorul AppProvider');
  return ctx;
}
