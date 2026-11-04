import { useCallback, useEffect, useState } from 'react';
import { Share2, File, XCircle, Download, User, Eye, Link2, Copy, Lock } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { api } from '../lib/apiClient';
import type { SharedByMe, SharedWithMe, ShareLinkInfo } from '../lib/types';
import { formatDateTime, formatSize } from '../lib/utils';
import { FileDetails } from '../components/files/FileDetails';

type SharedTab = 'with-me' | 'by-me' | 'links';

export function Shared() {
  const { run } = useApp();
  const [tab, setTab] = useState<SharedTab>('with-me');
  const [byMe, setByMe] = useState<SharedByMe[]>([]);
  const [withMe, setWithMe] = useState<SharedWithMe[]>([]);
  const [links, setLinks] = useState<ShareLinkInfo[]>([]);
  const [details, setDetails] = useState<SharedWithMe | null>(null);

  const load = useCallback(async () => {
    const [a, b, c] = await Promise.all([api.sharedByMe(), api.sharedWithMe(), api.links()]);
    setByMe(a);
    setWithMe(b);
    setLinks(c);
  }, []);

  useEffect(() => { load().catch(() => {}); }, [load]);

  const tabBtn = (id: SharedTab, label: string, count: number) => (
    <button onClick={() => setTab(id)}
      className={`pb-3 text-sm font-semibold border-b-2 cursor-pointer ${tab === id ? 'border-blue-600 text-blue-600' : 'border-transparent text-slate-500 hover:text-slate-800'}`}>
      {label} <span className="ml-1 text-xs text-slate-400">{count}</span>
    </button>
  );

  const empty = (text: string) => (
    <div className="p-16 text-center">
      <div className="w-16 h-16 bg-blue-50 text-blue-600 rounded-2xl flex items-center justify-center mx-auto mb-4"><Share2 size={32} /></div>
      <p className="text-sm text-slate-400 max-w-sm mx-auto">{text}</p>
    </div>
  );

  const th = 'py-3.5 px-6';

  return (
    <div className="max-w-6xl mx-auto space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-800 tracking-tight">Partajate</h1>
        <p className="text-sm text-slate-500 mt-1">Acces acordat altor utilizatori, primit de la ei și link-uri publice cu expirare</p>
      </div>

      <div className="flex border-b border-slate-200 gap-8">
        {tabBtn('with-me', 'Partajate cu mine', withMe.length)}
        {tabBtn('by-me', 'Partajate de mine', byMe.length)}
        {tabBtn('links', 'Link-uri publice', links.length)}
      </div>

      <div className="bg-white rounded-2xl border border-slate-200 shadow-sm overflow-hidden">
        {tab === 'with-me' && (withMe.length === 0 ? empty('Nimeni nu a partajat încă fișiere cu tine.') : (
          <table className="w-full text-left text-sm text-slate-600">
            <thead className="bg-slate-50 text-[11px] uppercase tracking-wider text-slate-400 font-semibold border-b border-slate-100">
              <tr><th className={th}>Nume</th><th className={th}>Proprietar</th><th className={th}>Permisiune</th><th className={th}>Dimensiune</th><th className={`${th} text-right`}>Acțiuni</th></tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {withMe.map(s => (
                <tr key={s.id} className="hover:bg-slate-50">
                  <td className="py-4 px-6 font-medium text-slate-800"><span className="flex items-center gap-3"><File size={16} className="text-slate-400" />{s.name}</span></td>
                  <td className="py-4 px-6">{s.owner}</td>
                  <td className="py-4 px-6"><PermBadge p={s.permission} /></td>
                  <td className="py-4 px-6 whitespace-nowrap">{formatSize(s.size)}</td>
                  <td className="py-4 px-6 text-right whitespace-nowrap">
                    <div className="flex justify-end gap-2">
                      <button title="Detalii" onClick={() => setDetails(s)} className="p-1.5 text-slate-400 hover:text-blue-600 hover:bg-blue-50 rounded-lg cursor-pointer"><Eye size={16} /></button>
                      <button title="Descarcă" onClick={() => api.download(s.fileId)} className="p-1.5 text-slate-400 hover:text-blue-600 hover:bg-blue-50 rounded-lg cursor-pointer"><Download size={16} /></button>
                      <button title="Renunță la acces" onClick={async () => { if (await run(() => api.revokeShare(s.id), 'Ai renunțat la acces')) load(); }}
                        className="p-1.5 text-slate-400 hover:text-red-600 hover:bg-red-50 rounded-lg cursor-pointer"><XCircle size={16} /></button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        ))}

        {tab === 'by-me' && (byMe.length === 0 ? empty('Mergi în „Fișierele mele” și apasă iconița de partajare din dreptul unui fișier.') : (
          <table className="w-full text-left text-sm text-slate-600">
            <thead className="bg-slate-50 text-[11px] uppercase tracking-wider text-slate-400 font-semibold border-b border-slate-100">
              <tr><th className={th}>Nume</th><th className={th}>Partajat cu</th><th className={th}>Permisiune</th><th className={th}>Data</th><th className={`${th} text-right`}>Acțiuni</th></tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {byMe.map(s => (
                <tr key={s.id} className="hover:bg-slate-50">
                  <td className="py-4 px-6 font-medium text-slate-800"><span className="flex items-center gap-3"><File size={16} className="text-slate-400" />{s.name}</span></td>
                  <td className="py-4 px-6"><span className="flex items-center gap-1.5 bg-blue-50 text-blue-700 text-xs px-2.5 py-1 rounded-full font-medium w-fit"><User size={12} />{s.sharedWith}</span></td>
                  <td className="py-4 px-6"><PermBadge p={s.permission} /></td>
                  <td className="py-4 px-6 whitespace-nowrap text-slate-400">{formatDateTime(s.sharedAt)}</td>
                  <td className="py-4 px-6 text-right">
                    <button onClick={async () => { if (await run(() => api.revokeShare(s.id), 'Acces retras')) load(); }}
                      className="inline-flex items-center gap-1.5 px-2.5 py-1 bg-red-50 hover:bg-red-100 text-red-600 font-medium text-xs rounded-lg cursor-pointer">
                      <XCircle size={14} /> Retrage accesul
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        ))}

        {tab === 'links' && (links.length === 0 ? empty('Nu ai link-uri publice active. Le poți crea din fereastra de partajare a unui fișier.') : (
          <table className="w-full text-left text-sm text-slate-600">
            <thead className="bg-slate-50 text-[11px] uppercase tracking-wider text-slate-400 font-semibold border-b border-slate-100">
              <tr><th className={th}>Fișier</th><th className={th}>Permisiune</th><th className={th}>Expiră</th><th className={th}>Descărcări</th><th className={`${th} text-right`}>Acțiuni</th></tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {links.map(l => (
                <tr key={l.id} className={`hover:bg-slate-50 ${l.expired ? 'opacity-50' : ''}`}>
                  <td className="py-4 px-6 font-medium text-slate-800">
                    <span className="flex items-center gap-2"><Link2 size={16} className="text-slate-400" />{l.name}{l.passwordProtected && <Lock size={12} className="text-amber-500" />}</span>
                  </td>
                  <td className="py-4 px-6"><PermBadge p={l.permission} /></td>
                  <td className="py-4 px-6 whitespace-nowrap">{l.expired ? 'expirat' : formatDateTime(l.expiresAt)}</td>
                  <td className="py-4 px-6">{l.downloads}</td>
                  <td className="py-4 px-6 text-right whitespace-nowrap">
                    <div className="flex justify-end gap-2">
                      <button title="Copiază link-ul" onClick={() => run(() => navigator.clipboard.writeText(api.linkUrl(l.token)), 'Link copiat')}
                        className="p-1.5 text-slate-400 hover:text-blue-600 hover:bg-blue-50 rounded-lg cursor-pointer"><Copy size={16} /></button>
                      <button title="Revocă" onClick={async () => { if (await run(() => api.revokeLink(l.id), 'Link revocat')) load(); }}
                        className="p-1.5 text-slate-400 hover:text-red-600 hover:bg-red-50 rounded-lg cursor-pointer"><XCircle size={16} /></button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        ))}
      </div>

      {details && (
        <FileDetails fileId={details.fileId} name={details.name} size={details.size} contentType={details.contentType}
          canWrite={details.permission === 'WRITE'} isOwner={false} onClose={() => setDetails(null)} onChanged={load} />
      )}
    </div>
  );
}

function PermBadge({ p }: { p: 'READ' | 'WRITE' }) {
  return p === 'WRITE'
    ? <span className="text-[11px] font-semibold px-2 py-0.5 rounded-full bg-amber-50 text-amber-700">scriere</span>
    : <span className="text-[11px] font-semibold px-2 py-0.5 rounded-full bg-slate-100 text-slate-600">citire</span>;
}

export default Shared;
