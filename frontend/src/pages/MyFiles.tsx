import { useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate, useParams, useSearchParams } from 'react-router-dom';
import {
  UploadCloud, FolderPlus, Folder, File, Download, Trash2, ChevronRight, Share2, Eye, Pencil,
  ArrowUpDown, Image as ImageIcon, FileText,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import { api } from '../lib/apiClient';
import type { FileItem } from '../lib/types';
import { fileKind, formatDateTime, formatSize } from '../lib/utils';
import { Field, Modal, PrimaryButton, SecondaryButton } from '../components/ui/Field';
import { FileDetails } from '../components/files/FileDetails';
import { ShareModal } from '../components/files/ShareModal';

type SortKey = 'name' | 'date' | 'size';
type Filter = 'all' | 'folder' | 'image' | 'pdf' | 'text' | 'other';
const DRAG_TYPE = 'application/x-cloudestorage-file';

export function MyFiles() {
  const { items, uploadFiles, refreshFiles, refreshUser, run } = useApp();
  const { folderId } = useParams<{ folderId?: string }>();
  const [searchParams, setSearchParams] = useSearchParams();
  const navigate = useNavigate();
  const fileInputRef = useRef<HTMLInputElement>(null);

  const currentFolderId = folderId ? Number(folderId) : null;
  const folders = items.filter(i => i.type === 'folder');
  const currentFolder = folders.find(f => f.id === currentFolderId);

  const [newFolder, setNewFolder] = useState<string | null>(null);
  const [renaming, setRenaming] = useState<{ item: FileItem; name: string } | null>(null);
  const [shareTarget, setShareTarget] = useState<FileItem | null>(null);
  const [details, setDetails] = useState<FileItem | null>(null);
  const [sortKey, setSortKey] = useState<SortKey>('name');
  const [sortAsc, setSortAsc] = useState(true);
  const [filter, setFilter] = useState<Filter>('all');
  const [osDragOver, setOsDragOver] = useState(false);
  const [dropTarget, setDropTarget] = useState<string | null>(null);

  useEffect(() => { refreshFiles(); }, [refreshFiles]);

  // deschidere directă din căutare (?open=ID)
  useEffect(() => {
    const open = searchParams.get('open');
    if (!open) return;
    const f = items.find(i => i.type === 'file' && i.id === Number(open));
    if (f) {
      setDetails(f);
      setSearchParams({}, { replace: true });
    }
  }, [items, searchParams, setSearchParams]);

  // calea curentă (breadcrumb)
  const path = useMemo(() => {
    const out: FileItem[] = [];
    let cur = currentFolder;
    let guard = 0;
    while (cur && guard++ < 100) {
      out.unshift(cur);
      cur = folders.find(f => f.id === cur!.parentId);
    }
    return out;
  }, [currentFolder, folders]);

  const displayed = useMemo(() => {
    const list = items.filter(i => i.parentId === currentFolderId).filter(i => {
      if (filter === 'all') return true;
      if (filter === 'folder') return i.type === 'folder';
      if (i.type === 'folder') return false;
      const k = fileKind(i.contentType);
      return filter === 'other' ? !['image', 'pdf', 'text'].includes(k) : k === filter;
    });
    const dir = sortAsc ? 1 : -1;
    return list.sort((a, b) => {
      if (a.type !== b.type) return a.type === 'folder' ? -1 : 1; // folderele mereu primele
      if (sortKey === 'size') return (a.size - b.size) * dir;
      if (sortKey === 'date') return (new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime()) * dir;
      return a.name.localeCompare(b.name, 'ro') * dir;
    });
  }, [items, currentFolderId, filter, sortKey, sortAsc]);

  function toggleSort(k: SortKey) {
    if (k === sortKey) setSortAsc(a => !a);
    else { setSortKey(k); setSortAsc(true); }
  }

  async function handleFiles(list: FileList | null) {
    if (!list || list.length === 0) return;
    await uploadFiles(Array.from(list), currentFolderId);
  }

  async function moveTo(fileId: number, folderId: number | null) {
    if (await run(() => api.moveFile(fileId, folderId), 'Fișier mutat')) await refreshFiles();
  }

  // drag & drop: fișiere din sistemul de operare => upload; rânduri interne => mutare în folder
  const onZoneDragOver = (e: React.DragEvent) => {
    if (e.dataTransfer.types.includes('Files')) {
      e.preventDefault();
      setOsDragOver(true);
    }
  };
  const onZoneDrop = (e: React.DragEvent) => {
    if (e.dataTransfer.types.includes('Files')) {
      e.preventDefault();
      setOsDragOver(false);
      handleFiles(e.dataTransfer.files);
    }
  };
  const dropProps = (key: string, folderId: number | null) => ({
    onDragOver: (e: React.DragEvent) => {
      if (e.dataTransfer.types.includes(DRAG_TYPE)) {
        e.preventDefault();
        setDropTarget(key);
      }
    },
    onDragLeave: () => setDropTarget(null),
    onDrop: (e: React.DragEvent) => {
      const id = e.dataTransfer.getData(DRAG_TYPE);
      if (id) {
        e.preventDefault();
        e.stopPropagation();
        setDropTarget(null);
        moveTo(Number(id), folderId);
      }
    },
  });

  async function createFolder(e: React.FormEvent) {
    e.preventDefault();
    if (!newFolder?.trim()) return;
    if (await run(() => api.createFolder(newFolder.trim(), currentFolderId), 'Folder creat')) {
      setNewFolder(null);
      await refreshFiles();
    }
  }

  async function rename(e: React.FormEvent) {
    e.preventDefault();
    if (!renaming) return;
    if (await run(() => api.rename(renaming.item, renaming.name.trim()), 'Redenumit')) {
      setRenaming(null);
      await refreshFiles();
    }
  }

  async function remove(item: FileItem) {
    if (await run(() => api.toTrash(item), `„${item.name}” a fost mutat în coș`)) {
      await Promise.all([refreshFiles(), refreshUser()]);
    }
  }

  const sortBtn = (k: SortKey, label: string) => (
    <button onClick={() => toggleSort(k)} className="flex items-center gap-1 uppercase cursor-pointer hover:text-slate-600">
      {label} <ArrowUpDown size={11} className={sortKey === k ? 'text-blue-600' : ''} />
    </button>
  );

  const iconFor = (item: FileItem) => {
    if (item.type === 'folder') return <Folder size={18} />;
    const k = fileKind(item.contentType);
    if (k === 'image') return <ImageIcon size={16} />;
    if (k === 'pdf' || k === 'text') return <FileText size={16} />;
    return <File size={16} />;
  };

  return (
    <div className="space-y-6 max-w-6xl mx-auto relative" onDragOver={onZoneDragOver} onDragLeave={() => setOsDragOver(false)} onDrop={onZoneDrop}>
      <div className="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-4">
        <div className="min-w-0">
          <h1 className="text-2xl font-bold text-slate-800 tracking-tight flex items-center gap-1.5 flex-wrap">
            <span {...dropProps('root', null)} onClick={() => navigate('/files')}
              className={`cursor-pointer rounded-lg px-1 -mx-1 ${currentFolderId ? 'text-slate-500 hover:underline' : ''} ${dropTarget === 'root' ? 'bg-blue-100' : ''}`}>
              Fișierele mele
            </span>
            {path.map(f => (
              <span key={f.key} className="flex items-center gap-1.5">
                <ChevronRight size={18} className="text-slate-400" />
                <span {...dropProps(f.key, f.id)} onClick={() => navigate(`/files/${f.id}`)}
                  className={`cursor-pointer rounded-lg px-1 -mx-1 ${f.id === currentFolderId ? '' : 'text-slate-500 hover:underline'} ${dropTarget === f.key ? 'bg-blue-100' : ''}`}>
                  {f.name}
                </span>
              </span>
            ))}
          </h1>
          <p className="text-sm text-slate-500 mt-1">Trage fișiere din calculator aici pentru upload, sau peste un folder pentru a le muta</p>
        </div>
        <div className="flex items-center gap-3">
          <SecondaryButton onClick={() => setNewFolder('')} className="flex items-center gap-2">
            <FolderPlus size={18} className="text-blue-600" /> Folder nou
          </SecondaryButton>
          <input type="file" ref={fileInputRef} className="hidden" multiple
            onChange={e => { handleFiles(e.target.files); e.target.value = ''; }} />
          <PrimaryButton onClick={() => fileInputRef.current?.click()} className="flex items-center gap-2">
            <UploadCloud size={18} /> Încarcă fișiere
          </PrimaryButton>
        </div>
      </div>

      <div className="flex flex-wrap gap-2">
        {([['all', 'Toate'], ['folder', 'Foldere'], ['image', 'Imagini'], ['pdf', 'PDF'], ['text', 'Text'], ['other', 'Altele']] as [Filter, string][]).map(([k, label]) => (
          <button key={k} onClick={() => setFilter(k)}
            className={`px-3 py-1.5 rounded-lg text-xs font-medium border cursor-pointer ${filter === k ? 'bg-blue-50 text-blue-600 border-blue-200' : 'bg-white text-slate-500 border-slate-200 hover:bg-slate-50'}`}>
            {label}
          </button>
        ))}
      </div>

      <div className={`bg-white rounded-2xl border shadow-sm overflow-hidden ${osDragOver ? 'border-blue-500 border-2 border-dashed' : 'border-slate-200'}`}>
        {displayed.length === 0 ? (
          <div className="p-16 text-center">
            <div className="w-16 h-16 bg-blue-50 text-blue-600 rounded-2xl flex items-center justify-center mx-auto mb-4">
              <UploadCloud size={32} />
            </div>
            <h3 className="text-base font-semibold text-slate-800 mb-1">{filter === 'all' ? 'Acest folder este gol' : 'Niciun element de acest tip'}</h3>
            <p className="text-sm text-slate-400 max-w-sm mx-auto">Trage fișiere aici sau apasă „Încarcă fișiere”. Fiecare fișier e criptat AES-256 înainte de a fi scris pe disc.</p>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm text-slate-600">
              <thead className="bg-slate-50 text-[11px] tracking-wider text-slate-400 font-semibold border-b border-slate-100">
                <tr>
                  <th className="py-3.5 px-6">{sortBtn('name', 'Nume')}</th>
                  <th className="py-3.5 px-6">{sortBtn('size', 'Dimensiune')}</th>
                  <th className="py-3.5 px-6">{sortBtn('date', 'Modificat')}</th>
                  <th className="py-3.5 px-6 text-right uppercase">Acțiuni</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {displayed.map(item => {
                  const isFolder = item.type === 'folder';
                  return (
                    <tr key={item.key}
                      draggable={!isFolder}
                      onDragStart={e => { if (!isFolder) { e.dataTransfer.setData(DRAG_TYPE, String(item.id)); e.dataTransfer.effectAllowed = 'move'; } }}
                      {...(isFolder ? dropProps(item.key, item.id) : {})}
                      onDoubleClick={() => (isFolder ? navigate(`/files/${item.id}`) : setDetails(item))}
                      onClick={() => isFolder && navigate(`/files/${item.id}`)}
                      className={`transition select-none ${isFolder ? 'cursor-pointer' : 'cursor-grab'} ${dropTarget === item.key ? 'bg-blue-50 outline-2 outline-dashed outline-blue-500' : 'hover:bg-slate-50'}`}>
                      <td className="py-3.5 px-6">
                        <div className="flex items-center gap-3 font-medium text-slate-800">
                          <div className={`p-2 rounded-lg ${isFolder ? 'bg-amber-50 text-amber-600' : 'bg-slate-100 text-slate-500'}`}>{iconFor(item)}</div>
                          <span className="truncate max-w-xs sm:max-w-md">{item.name}</span>
                        </div>
                      </td>
                      <td className="py-3.5 px-6 text-slate-500 whitespace-nowrap">{isFolder ? 'Folder' : formatSize(item.size)}</td>
                      <td className="py-3.5 px-6 text-slate-400 whitespace-nowrap">{formatDateTime(item.createdAt)}</td>
                      <td className="py-3.5 px-6 text-right whitespace-nowrap" onClick={e => e.stopPropagation()}>
                        <div className="flex items-center justify-end gap-1">
                          {!isFolder && (
                            <>
                              <IconBtn title="Detalii, versiuni, comentarii" onClick={() => setDetails(item)}><Eye size={16} /></IconBtn>
                              <IconBtn title="Partajează" onClick={() => setShareTarget(item)}><Share2 size={16} /></IconBtn>
                              <IconBtn title="Descarcă" onClick={() => api.download(item.id)}><Download size={16} /></IconBtn>
                            </>
                          )}
                          <IconBtn title="Redenumește" onClick={() => setRenaming({ item, name: item.name })}><Pencil size={16} /></IconBtn>
                          <IconBtn title="Mută în coș" danger onClick={() => remove(item)}><Trash2 size={16} /></IconBtn>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {newFolder !== null && (
        <Modal title="Folder nou" icon={<FolderPlus size={20} />} onClose={() => setNewFolder(null)}>
          <form onSubmit={createFolder} className="space-y-4">
            <Field label="Nume" autoFocus value={newFolder} onChange={e => setNewFolder(e.target.value)} placeholder="ex. Documente" />
            <div className="flex justify-end gap-2">
              <SecondaryButton type="button" onClick={() => setNewFolder(null)}>Anulează</SecondaryButton>
              <PrimaryButton type="submit" disabled={!newFolder.trim()}>Creează</PrimaryButton>
            </div>
          </form>
        </Modal>
      )}

      {renaming && (
        <Modal title="Redenumește" icon={<Pencil size={20} />} onClose={() => setRenaming(null)}>
          <form onSubmit={rename} className="space-y-4">
            <Field label="Nume nou" autoFocus value={renaming.name} onChange={e => setRenaming({ ...renaming, name: e.target.value })} />
            <div className="flex justify-end gap-2">
              <SecondaryButton type="button" onClick={() => setRenaming(null)}>Anulează</SecondaryButton>
              <PrimaryButton type="submit" disabled={!renaming.name.trim()}>Salvează</PrimaryButton>
            </div>
          </form>
        </Modal>
      )}

      {shareTarget && <ShareModal file={shareTarget} onClose={() => setShareTarget(null)} />}

      {details && (
        <FileDetails fileId={details.id} name={details.name} size={details.size} contentType={details.contentType}
          canWrite isOwner onClose={() => setDetails(null)} onChanged={() => { refreshFiles(); refreshUser(); }} />
      )}
    </div>
  );
}

function IconBtn({ children, title, onClick, danger }: { children: React.ReactNode; title: string; onClick: () => void; danger?: boolean }) {
  return (
    <button onClick={onClick} title={title}
      className={`p-1.5 text-slate-400 rounded-lg transition cursor-pointer ${danger ? 'hover:text-red-600 hover:bg-red-50' : 'hover:text-blue-600 hover:bg-blue-50'}`}>
      {children}
    </button>
  );
}

export default MyFiles;
