import type { ReactNode } from 'react';
import { Cloud, ShieldCheck } from 'lucide-react';

interface AuthLayoutProps {
  title?: string;
  subtitle?: string;
  children: ReactNode;
}

export function AuthLayout({ title, subtitle, children }: AuthLayoutProps) {
  return (
    <div className="min-h-screen bg-slate-50 flex flex-col items-center justify-center p-4">
      <div className="flex items-center gap-2.5 mb-6">
        <div className="w-9 h-9 bg-blue-600 rounded-xl flex items-center justify-center text-white shadow-md shadow-blue-500/20">
          <Cloud size={18} />
        </div>
        <span className="font-bold text-lg text-slate-800 tracking-tight">CloudEStorage</span>
      </div>
      <div className="w-full max-w-md bg-white p-8 rounded-2xl shadow-sm border border-slate-200">
        {(title || subtitle) && (
          <div className="text-center mb-6">
            {title && <h1 className="text-2xl font-semibold text-slate-800">{title}</h1>}
            {subtitle && <p className="text-sm text-slate-500 mt-1">{subtitle}</p>}
          </div>
        )}
        {children}
      </div>
      <p className="mt-6 text-xs text-slate-400 flex items-center gap-1.5">
        <ShieldCheck size={13} /> Fișiere criptate AES-256-GCM · parole BCrypt · 2FA TOTP
      </p>
    </div>
  );
}
