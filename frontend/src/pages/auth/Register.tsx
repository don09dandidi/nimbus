import { useState } from 'react';
import { User as UserIcon, Lock } from 'lucide-react';
import { AuthLayout } from './AuthLayout';
import { useApp } from '../../context/AppContext';
import { api } from '../../lib/apiClient';
import { Field, PrimaryButton } from '../../components/ui/Field';

export function Register({ onNavigateToLogin }: { onNavigateToLogin: () => void }) {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const { setUser } = useApp();

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError('');
    if (password !== confirm) {
      setError('Parolele nu coincid');
      return;
    }
    setLoading(true);
    try {
      const name = username.trim();
      await api.register(name, password);
      const r = await api.login(name, password);
      if ('user' in r) setUser(r.user);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Înregistrare eșuată');
    } finally {
      setLoading(false);
    }
  }

  return (
    <AuthLayout title="Creează un cont" subtitle="Stochează fișiere criptate, în siguranță">
      <form onSubmit={handleSubmit} className="space-y-4">
        <Field label="Username" icon={<UserIcon size={16} />} autoComplete="username" autoFocus
          value={username} onChange={e => setUsername(e.target.value)} placeholder="ex. daniel"
          hint="3–64 caractere: litere, cifre, . _ @ -" />
        <Field label="Parolă" icon={<Lock size={16} />} type="password" autoComplete="new-password"
          value={password} onChange={e => setPassword(e.target.value)} placeholder="Minim 8 caractere"
          hint="Litere + cifre/simboluri; nu poate fi o parolă compromisă și nu poate conține username-ul" />
        <Field label="Confirmă parola" icon={<Lock size={16} />} type="password" autoComplete="new-password"
          value={confirm} onChange={e => setConfirm(e.target.value)} placeholder="Reintrodu parola" />
        {error && <p className="text-sm text-red-600">{error}</p>}
        <PrimaryButton type="submit" disabled={loading || !username || !password} className="w-full">
          {loading ? 'Se creează contul...' : 'Creează cont'}
        </PrimaryButton>
      </form>
      <p className="mt-6 text-center text-sm text-slate-500">
        Ai deja cont?{' '}
        <button type="button" onClick={onNavigateToLogin} className="font-medium text-blue-600 cursor-pointer">Autentifică-te</button>
      </p>
    </AuthLayout>
  );
}
