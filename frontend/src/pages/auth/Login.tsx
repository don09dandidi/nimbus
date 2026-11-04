import { useState } from 'react';
import { User as UserIcon, Lock, KeyRound } from 'lucide-react';
import { AuthLayout } from './AuthLayout';
import { useApp } from '../../context/AppContext';
import { api } from '../../lib/apiClient';
import { Field, PrimaryButton } from '../../components/ui/Field';

export function Login({ onNavigateToRegister }: { onNavigateToRegister: () => void }) {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [challenge, setChallenge] = useState<string | null>(null);
  const [code, setCode] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const { setUser } = useApp();

  async function handleLogin(e: React.FormEvent) {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      const r = await api.login(username.trim(), password);
      if ('twoFactorRequired' in r) {
        setChallenge(r.challenge);
        setPassword('');
      } else {
        setUser(r.user);
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Autentificare eșuată');
    } finally {
      setLoading(false);
    }
  }

  async function handleCode(e: React.FormEvent) {
    e.preventDefault();
    if (!challenge) return;
    setError('');
    setLoading(true);
    try {
      setUser(await api.loginTwoFactor(challenge, code.trim()));
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Cod incorect';
      setError(msg);
      setCode('');
      if (msg.includes('expirat')) setChallenge(null);
    } finally {
      setLoading(false);
    }
  }

  if (challenge) {
    return (
      <AuthLayout title="Verificare în doi pași" subtitle="Introdu codul de 6 cifre din aplicația de autentificare">
        <form onSubmit={handleCode} className="space-y-4">
          <Field label="Cod 2FA" icon={<KeyRound size={16} />} inputMode="numeric" autoComplete="one-time-code"
            maxLength={6} autoFocus value={code} onChange={e => setCode(e.target.value.replace(/\D/g, ''))} placeholder="123456" />
          {error && <p className="text-sm text-red-600">{error}</p>}
          <PrimaryButton type="submit" disabled={loading || code.length !== 6} className="w-full">
            {loading ? 'Se verifică...' : 'Verifică'}
          </PrimaryButton>
          <button type="button" onClick={() => { setChallenge(null); setError(''); }} className="w-full text-xs text-slate-500 hover:text-slate-800 cursor-pointer">
            ← Înapoi la autentificare
          </button>
        </form>
      </AuthLayout>
    );
  }

  return (
    <AuthLayout title="Bine ai revenit" subtitle="Autentifică-te în contul tău CloudEStorage">
      <form onSubmit={handleLogin} className="space-y-4">
        <Field label="Username" icon={<UserIcon size={16} />} autoComplete="username" autoFocus
          value={username} onChange={e => setUsername(e.target.value)} placeholder="ex. daniel" />
        <Field label="Parolă" icon={<Lock size={16} />} type="password" autoComplete="current-password"
          value={password} onChange={e => setPassword(e.target.value)} placeholder="••••••••" />
        {error && <p className="text-sm text-red-600">{error}</p>}
        <PrimaryButton type="submit" disabled={loading || !username || !password} className="w-full">
          {loading ? 'Se conectează...' : 'Autentificare'}
        </PrimaryButton>
      </form>
      <p className="mt-6 text-center text-sm text-slate-500">
        Nu ai cont?{' '}
        <button type="button" onClick={onNavigateToRegister} className="font-medium text-blue-600 cursor-pointer">Creează cont</button>
      </p>
    </AuthLayout>
  );
}
