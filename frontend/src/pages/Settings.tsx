import { useCallback, useEffect, useState } from 'react';
import QRCode from 'qrcode';
import { User as UserIcon, Lock, Shield, Monitor, LogOut, Moon, Sun, KeyRound, ShieldCheck, ShieldOff } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { api } from '../lib/apiClient';
import type { SessionInfo } from '../lib/types';
import { formatDateTime, formatSize } from '../lib/utils';
import { Field, PrimaryButton, SecondaryButton } from '../components/ui/Field';

type SettingsTab = 'profile' | 'security' | 'sessions' | 'preferences';

export function Settings() {
  const { user } = useApp();
  const [tab, setTab] = useState<SettingsTab>('profile');

  const tabBtn = (id: SettingsTab, label: string, Icon: typeof UserIcon) => (
    <button onClick={() => setTab(id)}
      className={`pb-3 text-sm font-semibold transition border-b-2 cursor-pointer flex items-center gap-2 ${tab === id ? 'border-blue-600 text-blue-600' : 'border-transparent text-slate-500 hover:text-slate-800'}`}>
      <Icon size={16} /> {label}
    </button>
  );

  if (!user) return null;

  return (
    <div className="max-w-4xl mx-auto space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-800 tracking-tight">Setări cont</h1>
        <p className="text-sm text-slate-500 mt-1">Profil, securitate, sesiuni active și preferințe</p>
      </div>
      <div className="flex border-b border-slate-200 gap-6 flex-wrap">
        {tabBtn('profile', 'Profil', UserIcon)}
        {tabBtn('security', 'Parolă & 2FA', Lock)}
        {tabBtn('sessions', 'Sesiuni active', Monitor)}
        {tabBtn('preferences', 'Preferințe', Moon)}
      </div>
      {tab === 'profile' && <Profile />}
      {tab === 'security' && <Security />}
      {tab === 'sessions' && <Sessions />}
      {tab === 'preferences' && <Preferences />}
    </div>
  );
}

const card = 'bg-white rounded-2xl border border-slate-200 shadow-sm p-6';

function Profile() {
  const { user } = useApp();
  if (!user) return null;
  const rows: [string, string][] = [
    ['Username', user.username],
    ['Cont creat', formatDateTime(user.createdAt)],
    ['Spațiu folosit', `${formatSize(user.storageUsed)} din ${formatSize(user.storageLimit)}`],
    ['Autentificare în doi pași', user.twoFactorEnabled ? 'activă' : 'inactivă'],
  ];
  return (
    <div className={`${card} space-y-6`}>
      <div className="flex items-center gap-5 pb-6 border-b border-slate-100">
        <div className="w-16 h-16 bg-blue-600 rounded-2xl flex items-center justify-center text-white text-2xl font-bold">{user.username[0]?.toUpperCase()}</div>
        <div>
          <h3 className="text-lg font-bold text-slate-800">{user.username}</h3>
          <p className="text-xs text-slate-400 mt-0.5 flex items-center gap-1"><Shield size={12} /> Fișierele tale sunt criptate AES-256-GCM pe server</p>
        </div>
      </div>
      <dl className="grid grid-cols-1 sm:grid-cols-2 gap-4">
        {rows.map(([k, v]) => (
          <div key={k}>
            <dt className="text-xs font-semibold text-slate-400">{k}</dt>
            <dd className="text-sm text-slate-800 mt-0.5">{v}</dd>
          </div>
        ))}
      </dl>
    </div>
  );
}

function Security() {
  const { user, refreshUser, run } = useApp();
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [confirm, setConfirm] = useState('');
  const [setup, setSetup] = useState<{ secret: string; qr: string } | null>(null);
  const [code, setCode] = useState('');
  const [disablePw, setDisablePw] = useState('');
  const [disableCode, setDisableCode] = useState('');

  async function changePassword(e: React.FormEvent) {
    e.preventDefault();
    if (next !== confirm) {
      await run(async () => { throw new Error('Parolele noi nu coincid'); });
      return;
    }
    if (await run(() => api.changePassword(current, next), 'Parola a fost schimbată; celelalte sesiuni au fost deconectate')) {
      setCurrent(''); setNext(''); setConfirm('');
    }
  }

  async function startSetup() {
    await run(async () => {
      const s = await api.twoFactorSetup();
      const qr = await QRCode.toDataURL(s.otpauthUri, { margin: 1, width: 200 }); // QR generat local, secretul nu pleacă spre terți
      setSetup({ secret: s.secret, qr });
    });
  }

  async function enable(e: React.FormEvent) {
    e.preventDefault();
    if (await run(() => api.twoFactorEnable(code), '2FA activat')) {
      setSetup(null); setCode('');
      await refreshUser();
    }
  }

  async function disable(e: React.FormEvent) {
    e.preventDefault();
    if (await run(() => api.twoFactorDisable(disablePw, disableCode), '2FA dezactivat')) {
      setDisablePw(''); setDisableCode('');
      await refreshUser();
    }
  }

  return (
    <div className="space-y-6">
      <div className={card}>
        <form onSubmit={changePassword} className="space-y-4 max-w-md">
          <h4 className="text-xs uppercase tracking-wider text-slate-400 font-bold">Schimbă parola</h4>
          <Field label="Parola curentă" type="password" autoComplete="current-password" value={current} onChange={e => setCurrent(e.target.value)} />
          <Field label="Parola nouă" type="password" autoComplete="new-password" value={next} onChange={e => setNext(e.target.value)}
            hint="Minim 8 caractere, litere + cifre/simboluri, nu o parolă compromisă" />
          <Field label="Confirmă parola nouă" type="password" autoComplete="new-password" value={confirm} onChange={e => setConfirm(e.target.value)} />
          <PrimaryButton type="submit" disabled={!current || !next}>Actualizează parola</PrimaryButton>
        </form>
      </div>

      <div className={card}>
        <div className="flex items-center justify-between pb-4 border-b border-slate-100 mb-4">
          <div>
            <h4 className="text-sm font-bold text-slate-800">Autentificare în doi pași (TOTP)</h4>
            <p className="text-xs text-slate-400 mt-0.5">Google Authenticator, Authy, 1Password, Microsoft Authenticator</p>
          </div>
          {user?.twoFactorEnabled
            ? <span className="px-3 py-1 bg-emerald-50 text-emerald-600 font-semibold text-xs rounded-full flex items-center gap-1.5"><ShieldCheck size={12} /> Activ</span>
            : <span className="px-3 py-1 bg-amber-50 text-amber-600 font-semibold text-xs rounded-full flex items-center gap-1.5"><ShieldOff size={12} /> Inactiv</span>}
        </div>

        {user?.twoFactorEnabled ? (
          <form onSubmit={disable} className="space-y-4 max-w-md">
            <p className="text-xs text-slate-500">Pentru a dezactiva 2FA, confirmă cu parola și un cod curent.</p>
            <Field label="Parola" type="password" value={disablePw} onChange={e => setDisablePw(e.target.value)} />
            <Field label="Cod 2FA" inputMode="numeric" maxLength={6} value={disableCode} onChange={e => setDisableCode(e.target.value.replace(/\D/g, ''))} />
            <SecondaryButton type="submit" disabled={!disablePw || disableCode.length !== 6}>Dezactivează 2FA</SecondaryButton>
          </form>
        ) : setup ? (
          <form onSubmit={enable} className="flex flex-col sm:flex-row gap-6">
            <img src={setup.qr} alt="Cod QR pentru aplicația de autentificare" className="w-48 h-48 rounded-xl border border-slate-200 bg-white" />
            <div className="space-y-4 flex-1">
              <p className="text-sm text-slate-600">1. Scanează codul QR cu aplicația de autentificare (sau introdu manual cheia).</p>
              <code className="block text-xs bg-slate-100 text-slate-700 p-2.5 rounded-lg break-all">{setup.secret}</code>
              <p className="text-sm text-slate-600">2. Introdu codul de 6 cifre afișat pentru a confirma.</p>
              <Field label="Cod" icon={<KeyRound size={16} />} inputMode="numeric" maxLength={6} autoFocus value={code}
                onChange={e => setCode(e.target.value.replace(/\D/g, ''))} placeholder="123456" />
              <div className="flex gap-2">
                <PrimaryButton type="submit" disabled={code.length !== 6}>Activează</PrimaryButton>
                <SecondaryButton type="button" onClick={() => setSetup(null)}>Anulează</SecondaryButton>
              </div>
            </div>
          </form>
        ) : (
          <PrimaryButton onClick={startSetup}>Configurează 2FA</PrimaryButton>
        )}
      </div>
    </div>
  );
}

function Sessions() {
  const { run, setUser } = useApp();
  const [sessions, setSessions] = useState<SessionInfo[]>([]);
  const load = useCallback(() => api.sessions().then(setSessions).catch(() => {}), []);
  useEffect(() => { load(); }, [load]);

  async function logoutAll() {
    if (await run(() => api.logoutAll(), 'Toate sesiunile au fost închise')) setUser(null);
  }

  return (
    <div className={`${card} space-y-4`}>
      <div className="flex items-center justify-between">
        <div>
          <h4 className="text-sm font-bold text-slate-800">Sesiuni active</h4>
          <p className="text-xs text-slate-400">Fiecare autentificare creează o sesiune (24 h). Revocă orice dispozitiv necunoscut.</p>
        </div>
        <SecondaryButton onClick={logoutAll} className="flex items-center gap-2 !text-red-600"><LogOut size={16} /> Deconectează-te peste tot</SecondaryButton>
      </div>
      <div className="divide-y divide-slate-100">
        {sessions.map(s => (
          <div key={s.id} className="flex items-center gap-3 py-3">
            <Monitor size={18} className="text-slate-400 shrink-0" />
            <div className="flex-1 min-w-0">
              <p className="text-sm text-slate-800 truncate">
                {s.userAgent || 'Dispozitiv necunoscut'} {s.current && <span className="ml-1 text-[10px] px-1.5 py-0.5 rounded bg-emerald-50 text-emerald-600">sesiunea curentă</span>}
              </p>
              <p className="text-xs text-slate-400">IP {s.ip || '—'} · conectat {formatDateTime(s.createdAt)} · expiră {formatDateTime(s.expiresAt)}</p>
            </div>
            {!s.current && (
              <button onClick={async () => { if (await run(() => api.revokeSession(s.id), 'Sesiune revocată')) load(); }}
                className="text-xs font-medium px-2.5 py-1 bg-red-50 hover:bg-red-100 text-red-600 rounded-lg cursor-pointer">Revocă</button>
            )}
          </div>
        ))}
      </div>
    </div>
  );
}

function Preferences() {
  const { darkMode, setDarkMode } = useApp();
  return (
    <div className={card}>
      <div className="flex items-center justify-between py-2">
        <div>
          <p className="text-sm font-semibold text-slate-800 flex items-center gap-2">{darkMode ? <Moon size={16} /> : <Sun size={16} />} Temă întunecată</p>
          <p className="text-xs text-slate-400">Salvată în acest browser</p>
        </div>
        <button onClick={() => setDarkMode(!darkMode)} aria-label="Comută tema"
          className={`w-12 h-6 flex items-center rounded-full p-1 transition cursor-pointer ${darkMode ? 'bg-blue-600 justify-end' : 'bg-slate-200 justify-start'}`}>
          <div className="w-4 h-4 rounded-full shadow-md" style={{ background: '#fff' }} />
        </button>
      </div>
    </div>
  );
}

export default Settings;
