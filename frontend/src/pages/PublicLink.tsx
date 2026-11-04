import { useEffect, useRef, useState } from 'react';
import { useParams } from 'react-router-dom';
import { Download, Lock, UploadCloud, File } from 'lucide-react';
import { AuthLayout } from './auth/AuthLayout';
import { api } from '../lib/apiClient';
import type { PublicLink as PublicLinkInfo } from '../lib/types';
import { formatDateTime, formatSize } from '../lib/utils';
import { Field, PrimaryButton, SecondaryButton } from '../components/ui/Field';

// pagină publică pentru link-urile de partajare (nu necesită cont)
export function PublicLink() {
  const { token = '' } = useParams<{ token: string }>();
  const [info, setInfo] = useState<PublicLinkInfo | null>(null);
  const [error, setError] = useState('');
  const [password, setPassword] = useState('');
  const [message, setMessage] = useState('');
  const [progress, setProgress] = useState<number | null>(null);
  const input = useRef<HTMLInputElement>(null);

  useEffect(() => {
    api.publicLink(token).then(setInfo).catch(e => setError(e instanceof Error ? e.message : 'Link invalid'));
  }, [token]);

  async function download() {
    if (!info) return;
    setError('');
    try {
      await api.publicDownload(token, password, info.name);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Eroare');
    }
  }

  async function upload(e: React.ChangeEvent<HTMLInputElement>) {
    const f = e.target.files?.[0];
    e.target.value = '';
    if (!f) return;
    setError('');
    setMessage('');
    setProgress(0);
    try {
      const r = await api.publicUpload(token, f, password, setProgress);
      setMessage(`Versiunea ${r.version} a fost încărcată. Mulțumim!`);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Eroare');
    } finally {
      setProgress(null);
    }
  }

  if (!info) {
    return (
      <AuthLayout title="Fișier partajat">
        <p className="text-sm text-center text-slate-500">{error || 'Se încarcă...'}</p>
      </AuthLayout>
    );
  }

  return (
    <AuthLayout title="Fișier partajat cu tine" subtitle={info.expiresAt ? `Link valabil până la ${formatDateTime(info.expiresAt)}` : undefined}>
      <div className="space-y-4">
        <div className="flex items-center gap-3 bg-slate-50 border border-slate-100 rounded-xl p-4">
          <File size={20} className="text-blue-600 shrink-0" />
          <div className="min-w-0">
            <p className="text-sm font-semibold text-slate-800 truncate">{info.name}</p>
            <p className="text-xs text-slate-400">{formatSize(info.size)} · {info.permission === 'WRITE' ? 'citire și scriere' : 'doar citire'}</p>
          </div>
        </div>
        {info.passwordRequired && (
          <Field label="Parola link-ului" icon={<Lock size={16} />} type="password" value={password} onChange={e => setPassword(e.target.value)} autoFocus />
        )}
        {error && <p className="text-sm text-red-600">{error}</p>}
        {message && <p className="text-sm text-emerald-600">{message}</p>}
        <PrimaryButton onClick={download} disabled={info.passwordRequired && !password} className="w-full flex items-center justify-center gap-2">
          <Download size={16} /> Descarcă
        </PrimaryButton>
        {info.permission === 'WRITE' && (
          <>
            <input ref={input} type="file" className="hidden" onChange={upload} />
            <SecondaryButton onClick={() => input.current?.click()} disabled={progress !== null || (info.passwordRequired && !password)}
              className="w-full flex items-center justify-center gap-2">
              <UploadCloud size={16} /> {progress !== null ? `Se încarcă ${progress}%` : 'Încarcă o versiune nouă'}
            </SecondaryButton>
          </>
        )}
      </div>
    </AuthLayout>
  );
}

export default PublicLink;
