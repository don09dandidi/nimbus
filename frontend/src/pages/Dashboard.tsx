import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { HardDrive, Files, Folder, Share2, Trash2, ArrowUpRight, File } from 'lucide-react';
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, PieChart, Pie, Cell } from 'recharts';
import { api } from '../lib/apiClient';
import type { Stats } from '../lib/types';
import { formatDateTime, formatSize } from '../lib/utils';

const COLORS = ['#2563eb', '#10b981', '#f59e0b', '#8b5cf6', '#ef4444', '#64748b'];

export function Dashboard() {
  const [stats, setStats] = useState<Stats | null>(null);
  const navigate = useNavigate();

  useEffect(() => { api.stats().then(setStats).catch(() => {}); }, []);

  if (!stats) {
    return <div className="flex justify-center p-16"><div className="w-8 h-8 border-4 border-blue-600 border-t-transparent rounded-full animate-spin" /></div>;
  }

  const pct = Math.min((stats.storageUsed / stats.storageLimit) * 100, 100);
  const daily = stats.dailyUploads.map(d => ({ ...d, label: new Date(d.date).toLocaleDateString('ro-RO', { day: '2-digit', month: '2-digit' }) }));
  const tiles = [
    { label: 'Fișiere', value: stats.fileCount, icon: Files, to: '/files' },
    { label: 'Foldere', value: stats.folderCount, icon: Folder, to: '/files' },
    { label: 'Partajate (de mine / cu mine)', value: `${stats.sharedByMe} / ${stats.sharedWithMe}`, icon: Share2, to: '/shared' },
    { label: 'În coș', value: stats.trashCount, icon: Trash2, to: '/trash' },
  ];

  return (
    <div className="space-y-6 max-w-6xl mx-auto">
      <div>
        <h1 className="text-2xl font-bold text-slate-800 tracking-tight">Tablou de bord</h1>
        <p className="text-sm text-slate-500 mt-1">Statistici reale despre stocarea ta</p>
      </div>

      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
        {tiles.map(t => (
          <button key={t.label} onClick={() => navigate(t.to)} className="bg-white p-5 rounded-2xl border border-slate-200 shadow-sm text-left hover:border-blue-200 transition cursor-pointer">
            <t.icon size={18} className="text-blue-600 mb-3" />
            <p className="text-2xl font-extrabold text-slate-800">{t.value}</p>
            <p className="text-xs text-slate-400 mt-1">{t.label}</p>
          </button>
        ))}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <div className="bg-white p-6 rounded-2xl border border-slate-200 shadow-sm">
          <div className="flex items-center gap-2 text-slate-500 text-xs font-semibold uppercase tracking-wider mb-3">
            <HardDrive size={16} className="text-blue-600" /> Stocare
          </div>
          <span className="text-3xl font-extrabold text-slate-800">{formatSize(stats.storageUsed)}</span>
          <span className="text-sm text-slate-400 font-medium ml-2">din {formatSize(stats.storageLimit)}</span>
          <div className="w-full h-3 bg-slate-100 rounded-full overflow-hidden mt-5">
            <div className={`h-full rounded-full ${pct >= 90 ? 'bg-red-500' : 'bg-blue-600'}`} style={{ width: `${Math.max(pct, stats.storageUsed ? 1 : 0)}%` }} />
          </div>
          <p className="text-xs text-slate-400 mt-3">Include toate versiunile păstrate și fișierele din coș.</p>

          <h2 className="text-sm font-bold text-slate-800 mt-6 mb-2">După tip</h2>
          {stats.byType.length === 0 ? <p className="text-xs text-slate-400">Niciun fișier încă.</p> : (
            <div className="flex items-center gap-4">
              <PieChart width={128} height={128}>
                <Pie data={stats.byType} dataKey="bytes" nameKey="type" cx="50%" cy="50%" innerRadius={34} outerRadius={60}
                  paddingAngle={2} stroke="none" isAnimationActive={false}>
                  {stats.byType.map((_, i) => <Cell key={i} fill={COLORS[i % COLORS.length]} />)}
                </Pie>
              </PieChart>
              <div className="space-y-1.5 text-xs flex-1">
                {stats.byType.map((t, i) => (
                  <div key={t.type} className="flex justify-between">
                    <span className="flex items-center gap-2 text-slate-600"><span className="w-2.5 h-2.5 rounded-full" style={{ background: COLORS[i % COLORS.length] }} />{t.type} ({t.count})</span>
                    <span className="font-semibold text-slate-800">{formatSize(t.bytes)}</span>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>

        <div className="bg-white p-6 rounded-2xl border border-slate-200 shadow-sm">
          <h2 className="text-sm font-bold text-slate-800 mb-4">Încărcări în ultimele 14 zile</h2>
          <div className="h-64">
            <ResponsiveContainer>
              <BarChart data={daily}>
                <XAxis dataKey="label" tick={{ fontSize: 10, fill: '#94a3b8' }} axisLine={false} tickLine={false} />
                <YAxis allowDecimals={false} tick={{ fontSize: 10, fill: '#94a3b8' }} axisLine={false} tickLine={false} width={24} />
                <Tooltip formatter={(v) => [v, 'fișiere']} />
                <Bar dataKey="count" fill="#2563eb" radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </div>
      </div>

      <div className="bg-white rounded-2xl border border-slate-200 shadow-sm overflow-hidden">
        <div className="p-5 px-6 border-b border-slate-100 flex justify-between items-center">
          <h2 className="text-sm font-bold text-slate-800">Fișiere recente</h2>
          <button onClick={() => navigate('/files')} className="text-xs text-blue-600 font-semibold flex items-center gap-1 cursor-pointer">Vezi toate <ArrowUpRight size={14} /></button>
        </div>
        {stats.recentFiles.length === 0 ? (
          <div className="p-12 text-center text-slate-400 text-sm">Niciun fișier încărcat încă.</div>
        ) : (
          <div className="divide-y divide-slate-100">
            {stats.recentFiles.map(f => (
              <div key={f.id} className="p-4 px-6 flex items-center justify-between">
                <div className="flex items-center gap-3 min-w-0">
                  <div className="p-2 bg-slate-50 border border-slate-100 rounded-lg"><File size={16} className="text-slate-400" /></div>
                  <div className="min-w-0">
                    <p className="text-sm font-medium text-slate-800 truncate">{f.name}</p>
                    <p className="text-xs text-slate-400">{formatDateTime(f.uploadedAt)}</p>
                  </div>
                </div>
                <span className="text-xs font-semibold text-slate-500">{formatSize(f.size)}</span>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}

export default Dashboard;
