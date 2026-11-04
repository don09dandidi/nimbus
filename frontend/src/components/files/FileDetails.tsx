import { useEffect, useRef, useState } from 'react';
import { Download, Eye, History, MessageSquare, RotateCcw, Send, UploadCloud, FileText } from 'lucide-react';
import { api } from '../../lib/apiClient';
import type { CommentInfo, FileVersionInfo } from '../../lib/types';
import { canPreview, fileKind, formatDateTime, formatSize } from '../../lib/utils';
import { Modal, PrimaryButton } from '../ui/Field';
import { useApp } from '../../context/AppContext';

interface Props {
  fileId: number;
  name: string;
  size: number;
  contentType?: string;
  canWrite: boolean;   // proprietar sau partajare WRITE: poate încărca versiuni noi
  isOwner: boolean;    // doar proprietarul restaurează versiuni
  onClose: () => void;
  onChanged?: () => void;
}

type DetailTab = 'preview' | 'versions' | 'comments';

export function FileDetails({ fileId, name, size, contentType, canWrite, isOwner, onClose, onChanged }: Props) {
  const { run } = useApp();
  const [tab, setTab] = useState<DetailTab>('preview');
  const [text, setText] = useState<string | null>(null);
  const [versions, setVersions] = useState<FileVersionInfo[]>([]);
  const [comments, setComments] = useState<CommentInfo[]>([]);
  const [comment, setComment] = useState('');
  const [progress, setProgress] = useState<number | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const versionInput = useRef<HTMLInputElement>(null);
  const kind = fileKind(contentType);

  useEffect(() => {
    if (tab === 'preview' && kind === 'text' && canPreview(contentType)) {
      api.previewText(fileId).then(t => setText(t.length > 200_000 ? t.slice(0, 200_000) + '\n…' : t)).catch(() => setText(null));
    }
    if (tab === 'versions') api.versions(fileId).then(setVersions).catch(() => setVersions([]));
    if (tab === 'comments') api.comments(fileId).then(setComments).catch(() => setComments([]));
  }, [tab, fileId, reloadKey]); // eslint-disable-line react-hooks/exhaustive-deps

  async function uploadVersion(e: React.ChangeEvent<HTMLInputElement>) {
    const f = e.target.files?.[0];
    e.target.value = '';
    if (!f) return;
    setProgress(0);
    const ok = await run(() => api.uploadVersion(fileId, f, setProgress), 'Versiune nouă încărcată');
    setProgress(null);
    if (ok) {
      setReloadKey(k => k + 1);
      onChanged?.();
    }
  }

  async function addComment(e: React.FormEvent) {
    e.preventDefault();
    if (!comment.trim()) return;
    const ok = await run(() => api.addComment(fileId, comment.trim()));
    if (ok) {
      setComment('');
      setReloadKey(k => k + 1);
    }
  }

  const tabBtn = (id: DetailTab, label: string, Icon: typeof Eye) => (
    <button onClick={() => setTab(id)}
      className={`pb-2.5 text-sm font-semibold border-b-2 flex items-center gap-1.5 cursor-pointer ${tab === id ? 'border-blue-600 text-blue-600' : 'border-transparent text-slate-500 hover:text-slate-800'}`}>
      <Icon size={15} /> {label}
    </button>
  );

  return (
    <Modal title={name} subtitle={`${formatSize(size)} · ${contentType || 'tip necunoscut'}`} icon={<FileText size={20} />} onClose={onClose} wide>
      <div className="flex gap-6 border-b border-slate-100 mb-4">
        {tabBtn('preview', 'Previzualizare', Eye)}
        {tabBtn('versions', 'Versiuni', History)}
        {tabBtn('comments', 'Comentarii', MessageSquare)}
      </div>

      {tab === 'preview' && (
        <div className="space-y-4">
          <div className="bg-slate-50 rounded-xl border border-slate-100 min-h-64 flex items-center justify-center overflow-hidden">
            {!canPreview(contentType) ? (
              <p className="text-sm text-slate-400 p-8 text-center">Previzualizarea nu este disponibilă pentru acest tip de fișier.</p>
            ) : kind === 'image' ? (
              <img src={api.previewUrl(fileId) + `&v=${reloadKey}`} alt={name} className="max-w-full max-h-[60vh] object-contain" />
            ) : kind === 'pdf' ? (
              <iframe src={api.previewUrl(fileId)} title={name} className="w-full h-[60vh] bg-white" />
            ) : (
              <pre className="w-full max-h-[60vh] overflow-auto p-4 text-xs text-slate-700 whitespace-pre-wrap font-mono">{text ?? 'Se încarcă...'}</pre>
            )}
          </div>
          <div className="flex justify-end">
            <PrimaryButton onClick={() => api.download(fileId)} className="flex items-center gap-2">
              <Download size={16} /> Descarcă
            </PrimaryButton>
          </div>
        </div>
      )}

      {tab === 'versions' && (
        <div className="space-y-3">
          {canWrite && (
            <div className="flex items-center justify-between bg-slate-50 rounded-xl p-3 border border-slate-100">
              <p className="text-xs text-slate-500">Încarcă o versiune nouă (același tip de fișier). Versiunile vechi rămân disponibile.</p>
              <input ref={versionInput} type="file" className="hidden" onChange={uploadVersion} />
              <PrimaryButton onClick={() => versionInput.current?.click()} disabled={progress !== null} className="flex items-center gap-2 shrink-0 ml-3">
                <UploadCloud size={16} /> {progress !== null ? `${progress}%` : 'Versiune nouă'}
              </PrimaryButton>
            </div>
          )}
          <div className="divide-y divide-slate-100">
            {versions.map(v => (
              <div key={v.version} className="flex items-center gap-3 py-3">
                <div className={`w-9 h-9 rounded-lg flex items-center justify-center text-xs font-bold ${v.current ? 'bg-blue-600 text-white' : 'bg-slate-100 text-slate-500'}`}>
                  v{v.version}
                </div>
                <div className="flex-1 min-w-0">
                  <p className="text-sm font-medium text-slate-800">
                    Versiunea {v.version} {v.current && <span className="ml-1 text-[10px] px-1.5 py-0.5 rounded bg-blue-50 text-blue-600">curentă</span>}
                  </p>
                  <p className="text-xs text-slate-400">{formatDateTime(v.createdAt)} · {formatSize(v.size)} · {v.createdBy}</p>
                </div>
                <button onClick={() => api.downloadVersion(fileId, v.version)} title="Descarcă versiunea"
                  className="p-1.5 text-slate-400 hover:text-blue-600 hover:bg-blue-50 rounded-lg cursor-pointer"><Download size={16} /></button>
                {isOwner && !v.current && (
                  <button title="Restaurează această versiune"
                    onClick={async () => { if (await run(() => api.restoreVersion(fileId, v.version), `Versiunea ${v.version} restaurată`)) { setReloadKey(k => k + 1); onChanged?.(); } }}
                    className="p-1.5 text-slate-400 hover:text-emerald-600 hover:bg-emerald-50 rounded-lg cursor-pointer"><RotateCcw size={16} /></button>
                )}
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === 'comments' && (
        <div className="space-y-4">
          <div className="space-y-3 max-h-80 overflow-y-auto">
            {comments.length === 0 && <p className="text-xs text-slate-400 text-center py-6">Niciun comentariu încă</p>}
            {comments.map(c => (
              <div key={c.id} className="flex items-start gap-2.5">
                <div className="w-7 h-7 rounded-full bg-blue-600 text-white flex items-center justify-center text-xs font-semibold shrink-0">
                  {c.user[0]?.toUpperCase()}
                </div>
                <div className="min-w-0">
                  <p className="text-xs"><span className="font-semibold text-slate-800">{c.user}</span> <span className="text-slate-400">{formatDateTime(c.createdAt)}</span></p>
                  <p className="text-sm text-slate-700 whitespace-pre-wrap break-words">{c.text}</p>
                </div>
              </div>
            ))}
          </div>
          <form onSubmit={addComment} className="flex gap-2">
            <input value={comment} onChange={e => setComment(e.target.value)} maxLength={2000} placeholder="Scrie un comentariu..."
              className="flex-1 px-3.5 py-2.5 bg-white border border-slate-200 rounded-xl text-sm text-slate-800 focus:outline-none focus:border-blue-500" />
            <PrimaryButton type="submit" disabled={!comment.trim()}><Send size={16} /></PrimaryButton>
          </form>
        </div>
      )}
    </Modal>
  );
}
