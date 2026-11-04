import { useState } from 'react';
import { Share2, Link2, Copy, Check } from 'lucide-react';
import { api } from '../../lib/apiClient';
import type { FileItem, Permission } from '../../lib/types';
import { Field, Modal, PrimaryButton } from '../ui/Field';
import { useApp } from '../../context/AppContext';
import { formatDateTime } from '../../lib/utils';

const EXPIRY_OPTIONS = [
  { hours: 1, label: '1 oră' },
  { hours: 24, label: '24 de ore' },
  { hours: 24 * 7, label: '7 zile' },
  { hours: 24 * 30, label: '30 de zile' },
];

export function ShareModal({ file, onClose }: { file: FileItem; onClose: () => void }) {
  const { run } = useApp();
  const [mode, setMode] = useState<'user' | 'link'>('user');
  const [username, setUsername] = useState('');
  const [permission, setPermission] = useState<Permission>('READ');
  const [hours, setHours] = useState(24);
  const [password, setPassword] = useState('');
  const [created, setCreated] = useState<{ url: string; expiresAt: string } | null>(null);
  const [copied, setCopied] = useState(false);

  async function shareUser(e: React.FormEvent) {
    e.preventDefault();
    const ok = await run(() => api.share(file.id, username.trim(), permission), `Partajat cu ${username.trim()}`);
    if (ok) onClose();
  }

  async function createLink(e: React.FormEvent) {
    e.preventDefault();
    await run(async () => {
      const l = await api.createLink(file.id, { expiresInHours: hours, password: password || undefined, permission });
      setCreated({ url: api.linkUrl(l.token), expiresAt: l.expiresAt });
    }, 'Link creat');
  }

  async function copy() {
    if (!created) return;
    try {
      await navigator.clipboard.writeText(created.url);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch { /* clipboard indisponibil (http) — utilizatorul copiază manual */ }
  }

  const permSelect = (
    <div>
      <label className="block text-xs font-semibold text-slate-600 mb-1.5">Permisiune</label>
      <select value={permission} onChange={e => setPermission(e.target.value as Permission)}
        className="w-full px-3.5 py-2.5 bg-white border border-slate-200 rounded-xl text-sm text-slate-800 focus:outline-none focus:border-blue-500">
        <option value="READ">Citire (vizualizare și descărcare)</option>
        <option value="WRITE">Scriere (poate încărca versiuni noi)</option>
      </select>
    </div>
  );

  return (
    <Modal title={`Partajează „${file.name}”`} subtitle="Acces controlat: utilizator anume sau link cu expirare" icon={<Share2 size={20} />} onClose={onClose}>
      <div className="flex gap-2 mb-4 bg-slate-100 p-1 rounded-xl">
        {(['user', 'link'] as const).map(m => (
          <button key={m} onClick={() => { setMode(m); setCreated(null); }}
            className={`flex-1 py-2 text-xs font-semibold rounded-lg cursor-pointer ${mode === m ? 'bg-white text-slate-800 shadow-sm' : 'text-slate-500'}`}>
            {m === 'user' ? 'Cu un utilizator' : 'Link public'}
          </button>
        ))}
      </div>

      {mode === 'user' ? (
        <form onSubmit={shareUser} className="space-y-4">
          <Field label="Username destinatar" autoFocus required value={username} onChange={e => setUsername(e.target.value)} placeholder="ex. coleg" />
          {permSelect}
          <div className="flex justify-end">
            <PrimaryButton type="submit" disabled={!username.trim()}>Acordă acces</PrimaryButton>
          </div>
        </form>
      ) : created ? (
        <div className="space-y-4">
          <div className="flex items-center gap-2 bg-slate-50 border border-slate-200 rounded-xl p-2">
            <Link2 size={16} className="text-slate-400 shrink-0 ml-1" />
            <input readOnly value={created.url} onFocus={e => e.target.select()} className="flex-1 bg-transparent text-xs text-slate-700 outline-none" />
            <button onClick={copy} className="p-1.5 text-slate-500 hover:text-blue-600 cursor-pointer" title="Copiază">
              {copied ? <Check size={16} className="text-emerald-600" /> : <Copy size={16} />}
            </button>
          </div>
          <p className="text-xs text-slate-500">Expiră la {formatDateTime(created.expiresAt)}{password ? ' · protejat cu parolă' : ''}. Poți revoca link-ul oricând din „Partajate”.</p>
          <div className="flex justify-end"><PrimaryButton onClick={onClose}>Gata</PrimaryButton></div>
        </div>
      ) : (
        <form onSubmit={createLink} className="space-y-4">
          <div>
            <label className="block text-xs font-semibold text-slate-600 mb-1.5">Expiră după</label>
            <select value={hours} onChange={e => setHours(Number(e.target.value))}
              className="w-full px-3.5 py-2.5 bg-white border border-slate-200 rounded-xl text-sm text-slate-800 focus:outline-none focus:border-blue-500">
              {EXPIRY_OPTIONS.map(o => <option key={o.hours} value={o.hours}>{o.label}</option>)}
            </select>
          </div>
          <Field label="Parolă (opțional)" type="password" autoComplete="new-password" value={password}
            onChange={e => setPassword(e.target.value)} placeholder="Minim 6 caractere" hint="Fără parolă, oricine are link-ul îl poate deschide până la expirare." />
          {permSelect}
          <div className="flex justify-end"><PrimaryButton type="submit">Creează link</PrimaryButton></div>
        </form>
      )}
    </Modal>
  );
}
