import { useEffect, useRef, useState, type ReactNode } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  LayoutDashboard, FolderClosed, Share2, Trash2, Settings as SettingsIcon, HardDrive, LogOut, Search, Bell,
  Cloud, ShieldAlert, MessageSquare, CheckCheck, Moon, Sun, CheckCircle2, AlertCircle, X, FileText,
} from 'lucide-react';
import { useApp } from '../../context/AppContext';
import { api } from '../../lib/apiClient';
import type { SearchResult } from '../../lib/types';
import { formatSize, timeAgo } from '../../lib/utils';

export type Tab = 'dashboard' | 'files' | 'shared' | 'trash' | 'settings';

const navItems: { id: Tab; label: string; icon: typeof LayoutDashboard }[] = [
  { id: 'dashboard', label: 'Tablou de bord', icon: LayoutDashboard },
  { id: 'files', label: 'Fișierele mele', icon: FolderClosed },
  { id: 'shared', label: 'Partajate', icon: Share2 },
  { id: 'trash', label: 'Coș de gunoi', icon: Trash2 },
  { id: 'settings', label: 'Setări', icon: SettingsIcon },
];

const notifIcon = (type: string) =>
  type === 'security' ? <ShieldAlert size={16} className="text-red-500 shrink-0 mt-0.5" />
    : type === 'storage' ? <HardDrive size={16} className="text-amber-500 shrink-0 mt-0.5" />
      : type === 'message' ? <MessageSquare size={16} className="text-cyan-500 shrink-0 mt-0.5" />
        : <Share2 size={16} className="text-blue-500 shrink-0 mt-0.5" />;

export function AppLayout({ activeTab, children }: { activeTab: Tab; children: ReactNode }) {
  const {
    user, logout, notifications, unread, refreshNotifications, toasts, uploads, dismissUpload, darkMode, setDarkMode,
  } = useApp();
  const navigate = useNavigate();
  const [showNotifications, setShowNotifications] = useState(false);
  const [query, setQuery] = useState('');
  const [results, setResults] = useState<SearchResult[] | null>(null);
  const searchBox = useRef<HTMLDivElement>(null);

  // căutare (nume + conținut fișiere text), cu debounce
  useEffect(() => {
    const q = query.trim();
    if (q.length < 2) {
      setResults(null);
      return;
    }
    const t = setTimeout(async () => {
      try { setResults(await api.search(q)); } catch { setResults([]); }
    }, 300);
    return () => clearTimeout(t);
  }, [query]);

  useEffect(() => {
    const close = (e: MouseEvent) => {
      if (searchBox.current && !searchBox.current.contains(e.target as Node)) setResults(null);
    };
    document.addEventListener('mousedown', close);
    return () => document.removeEventListener('mousedown', close);
  }, []);

  const used = user?.storageUsed ?? 0;
  const limit = user?.storageLimit ?? 1;
  const percentage = Math.min(Math.round((used / limit) * 100), 100);

  async function openNotifications() {
    setShowNotifications(s => !s);
    await refreshNotifications();
  }

  async function markAllRead() {
    await api.readAll();
    await refreshNotifications();
  }

  return (
    <div className="flex h-screen bg-slate-50 overflow-hidden font-sans text-slate-800">
      <aside className="w-64 bg-white border-r border-slate-200 flex-col justify-between shrink-0 hidden md:flex">
        <div>
          <div className="p-6 flex items-center gap-3">
            <div className="w-9 h-9 bg-blue-600 rounded-xl flex items-center justify-center text-white shadow-md shadow-blue-500/20">
              <Cloud size={18} />
            </div>
            <span className="font-bold text-lg text-slate-800 tracking-tight">CloudEStorage</span>
          </div>
          <nav className="px-3 space-y-1">
            {navItems.map(item => {
              const Icon = item.icon;
              const isActive = activeTab === item.id;
              return (
                <button
                  key={item.id}
                  onClick={() => navigate(`/${item.id}`)}
                  className={`w-full flex items-center gap-3 px-3.5 py-2.5 rounded-xl text-sm font-medium transition-all cursor-pointer ${
                    isActive ? 'bg-blue-50 text-blue-600' : 'text-slate-500 hover:bg-slate-50 hover:text-slate-900'
                  }`}
                >
                  <Icon size={18} className={isActive ? 'text-blue-600' : 'text-slate-400'} />
                  {item.label}
                </button>
              );
            })}
          </nav>
        </div>

        <div className="p-4 border-t border-slate-100 space-y-4">
          <div className="bg-slate-50 p-3.5 rounded-xl border border-slate-100">
            <div className="flex items-center justify-between text-xs font-semibold text-slate-600 mb-2">
              <span className="flex items-center gap-1.5"><HardDrive size={13} /> Stocare utilizată</span>
              <span>{percentage}%</span>
            </div>
            <div className="w-full h-1.5 bg-slate-200 rounded-full overflow-hidden">
              <div className={`h-full rounded-full transition-all duration-300 ${percentage >= 90 ? 'bg-red-500' : 'bg-blue-600'}`}
                style={{ width: `${Math.max(percentage, used > 0 ? 1 : 0)}%` }} />
            </div>
            <p className="text-[11px] text-slate-400 mt-2">{formatSize(used)} din {formatSize(limit)}</p>
          </div>
          <div className="flex items-center justify-between pt-1">
            <div className="flex items-center gap-2.5 overflow-hidden">
              <div className="w-8 h-8 rounded-full bg-slate-100 border border-slate-200 flex items-center justify-center text-slate-600 font-medium text-xs shrink-0">
                {user?.username[0]?.toUpperCase()}
              </div>
              <div className="overflow-hidden">
                <p className="text-xs font-medium text-slate-800 truncate">{user?.username}</p>
                <p className="text-[10px] text-slate-400 truncate">{user?.twoFactorEnabled ? '2FA activ' : '2FA inactiv'}</p>
              </div>
            </div>
            <button onClick={() => logout()} title="Deconectare"
              className="p-1.5 text-slate-400 hover:text-red-600 hover:bg-red-50 rounded-lg transition cursor-pointer">
              <LogOut size={16} />
            </button>
          </div>
        </div>
      </aside>

      <div className="flex-1 flex flex-col min-w-0 overflow-hidden">
        <header className="h-16 border-b border-slate-200 bg-white px-4 md:px-8 flex items-center justify-between gap-4 sticky top-0 z-20">
          {/* navigație compactă pe ecrane mici */}
          <div className="flex md:hidden gap-1">
            {navItems.map(item => {
              const Icon = item.icon;
              return (
                <button key={item.id} onClick={() => navigate(`/${item.id}`)} title={item.label}
                  className={`p-2 rounded-lg ${activeTab === item.id ? 'bg-blue-50 text-blue-600' : 'text-slate-400'}`}>
                  <Icon size={18} />
                </button>
              );
            })}
          </div>

          <div className="relative w-full max-w-md" ref={searchBox}>
            <Search size={16} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400" />
            <input
              type="text"
              value={query}
              onChange={e => setQuery(e.target.value)}
              placeholder="Caută după nume sau conținut..."
              className="w-full bg-slate-50 border border-slate-200 rounded-xl pl-9 pr-4 py-2 text-sm text-slate-800 placeholder-slate-400 focus:outline-none focus:border-blue-500 transition"
            />
            {results && (
              <div className="absolute left-0 right-0 mt-2 bg-white rounded-2xl shadow-xl border border-slate-100 p-2 z-50 max-h-80 overflow-y-auto">
                {results.length === 0 ? (
                  <p className="text-xs text-slate-400 p-3">Niciun rezultat</p>
                ) : results.map(r => (
                  <button key={r.id}
                    onClick={() => {
                      setResults(null);
                      setQuery('');
                      navigate(r.folderId ? `/files/${r.folderId}?open=${r.id}` : `/files?open=${r.id}`);
                    }}
                    className="w-full text-left flex items-center gap-3 p-2.5 rounded-xl hover:bg-slate-50 cursor-pointer">
                    <FileText size={16} className="text-slate-400 shrink-0" />
                    <div className="min-w-0 flex-1">
                      <p className="text-sm text-slate-800 truncate">{r.originalFilename}</p>
                      <p className="text-[11px] text-slate-400">{formatSize(r.fileSize)} · {r.match === 'content' ? 'găsit în conținut' : 'găsit în nume'}</p>
                    </div>
                  </button>
                ))}
              </div>
            )}
          </div>

          <div className="flex items-center gap-2">
            <button onClick={() => setDarkMode(!darkMode)} title={darkMode ? 'Temă luminoasă' : 'Temă întunecată'}
              className="p-2 text-slate-500 hover:text-slate-800 hover:bg-slate-100 rounded-xl border border-slate-200 transition cursor-pointer">
              {darkMode ? <Sun size={18} /> : <Moon size={18} />}
            </button>
            <div className="relative">
              <button onClick={openNotifications} title="Notificări"
                className="p-2 text-slate-500 hover:text-slate-800 hover:bg-slate-100 rounded-xl border border-slate-200 transition relative cursor-pointer">
                <Bell size={18} />
                {unread > 0 && (
                  <span className="absolute -top-1 -right-1 min-w-4 h-4 px-1 bg-red-500 text-white text-[10px] font-bold rounded-full flex items-center justify-center">
                    {unread}
                  </span>
                )}
              </button>
              {showNotifications && (
                <div className="absolute right-0 mt-2 w-80 bg-white rounded-2xl shadow-xl border border-slate-100 p-4 z-50">
                  <div className="flex items-center justify-between pb-3 border-b border-slate-100">
                    <h4 className="text-sm font-bold text-slate-800">Notificări</h4>
                    {unread > 0 && (
                      <button onClick={markAllRead} className="text-[11px] text-blue-600 font-semibold flex items-center gap-1 cursor-pointer">
                        <CheckCheck size={12} /> Marchează citite
                      </button>
                    )}
                  </div>
                  <div className="divide-y divide-slate-100 max-h-80 overflow-y-auto mt-1">
                    {notifications.length === 0 && <p className="text-xs text-slate-400 py-4 text-center">Nicio notificare</p>}
                    {notifications.map(n => (
                      <div key={n.id}
                        onClick={async () => { if (!n.read) { await api.readOne(n.id); await refreshNotifications(); } }}
                        className={`py-2.5 flex items-start gap-2.5 cursor-pointer ${n.read ? 'opacity-60' : ''}`}>
                        {notifIcon(n.type)}
                        <div className="min-w-0">
                          <p className={`text-xs text-slate-700 ${n.read ? '' : 'font-semibold'}`}>{n.text}</p>
                          <p className="text-[10px] text-slate-400 mt-0.5">{timeAgo(n.createdAt)}</p>
                        </div>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>
            <button onClick={() => logout()} title="Deconectare"
              className="md:hidden p-2 text-slate-500 hover:text-red-600 rounded-xl border border-slate-200 cursor-pointer">
              <LogOut size={18} />
            </button>
          </div>
        </header>

        <main className="flex-1 overflow-y-auto p-4 md:p-8">{children}</main>
      </div>

      {/* progres upload (real, din XMLHttpRequest) */}
      {uploads.length > 0 && (
        <div className="fixed bottom-5 right-5 w-80 bg-white rounded-2xl border border-slate-200 shadow-lg p-4 z-40 space-y-3">
          {uploads.map(u => (
            <div key={u.id}>
              <div className="flex items-center justify-between text-xs mb-1.5">
                <span className="font-medium text-slate-700 truncate pr-2">{u.name}</span>
                <span className="flex items-center gap-1 shrink-0">
                  {u.status === 'error' ? <span className="text-red-600">eroare</span> : <span className="text-slate-400">{u.progress}%</span>}
                  <button onClick={() => dismissUpload(u.id)} className="text-slate-400 cursor-pointer"><X size={12} /></button>
                </span>
              </div>
              <div className="h-1.5 rounded-full overflow-hidden bg-slate-100">
                <div className={`h-full rounded-full transition-all ${u.status === 'error' ? 'bg-red-500' : u.status === 'done' ? 'bg-emerald-500' : 'bg-blue-600'}`}
                  style={{ width: `${u.status === 'error' ? 100 : u.progress}%` }} />
              </div>
              {u.error && <p className="text-[11px] text-red-600 mt-1">{u.error}</p>}
            </div>
          ))}
        </div>
      )}

      {/* mesaje (toast) */}
      <div className="fixed top-5 right-5 z-[60] space-y-2">
        {toasts.map(t => (
          <div key={t.id} className={`flex items-center gap-2 px-4 py-3 rounded-xl shadow-lg text-sm font-medium border ${
            t.kind === 'error' ? 'bg-red-50 text-red-700 border-red-100' : 'bg-emerald-50 text-emerald-700 border-emerald-100'}`}>
            {t.kind === 'error' ? <AlertCircle size={16} /> : <CheckCircle2 size={16} />}
            {t.text}
          </div>
        ))}
      </div>
    </div>
  );
}
