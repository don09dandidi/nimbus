import { useEffect, useState } from 'react';
import { Trash2, RotateCcw, XCircle, File, Folder } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { api } from '../lib/apiClient';
import type { FileItem } from '../lib/types';
import { formatDateTime, formatSize } from '../lib/utils';
import { Modal, PrimaryButton, SecondaryButton } from '../components/ui/Field';

export function RecycleBin() {
  const { trash, refreshTrash, refreshFiles, refreshUser, run } = useApp();
  const [confirm, setConfirm] = useState<FileItem | null>(null);

  useEffect(() => { refreshTrash(); }, [refreshTrash]);

  async function restore(item: FileItem) {
    if (await run(() => api.restore(item), `„${item.name}” a fost restaurat`)) {
      await Promise.all([refreshTrash(), refreshFiles()]);
    }
  }

  async function destroy(item: FileItem) {
    setConfirm(null);
    if (await run(() => api.deleteForever(item), `„${item.name}” a fost șters definitiv`)) {
      await Promise.all([refreshTrash(), refreshUser()]);
    }
  }

  return (
    <div className="space-y-6 max-w-6xl mx-auto">
      <div>
        <h1 className="text-2xl font-bold text-slate-800 tracking-tight">Coș de gunoi</h1>
        <p className="text-sm text-slate-500 mt-1">Elementele șterse pot fi restaurate sau eliminate definitiv (inclusiv de pe disc și toate versiunile)</p>
      </div>

      <div className="bg-white rounded-2xl border border-slate-200 shadow-sm overflow-hidden">
        {trash.length === 0 ? (
          <div className="p-16 text-center">
            <div className="w-16 h-16 bg-blue-50 text-blue-600 rounded-2xl flex items-center justify-center mx-auto mb-4"><Trash2 size={32} /></div>
            <h3 className="text-base font-semibold text-slate-800 mb-1">Coșul de gunoi este gol</h3>
            <p className="text-sm text-slate-400 max-w-sm mx-auto">Fișierele și folderele pe care le ștergi vor apărea aici.</p>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm text-slate-600">
              <thead className="bg-slate-50 text-[11px] uppercase tracking-wider text-slate-400 font-semibold border-b border-slate-100">
                <tr>
                  <th className="py-3.5 px-6">Nume</th>
                  <th className="py-3.5 px-6">Dimensiune</th>
                  <th className="py-3.5 px-6">Șters la</th>
                  <th className="py-3.5 px-6 text-right">Acțiuni</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {trash.map(item => {
                  const isFolder = item.type === 'folder';
                  return (
                    <tr key={item.key} className="hover:bg-slate-50">
                      <td className="py-4 px-6">
                        <div className="flex items-center gap-3 font-medium text-slate-800">
                          <div className={`p-2 rounded-lg ${isFolder ? 'bg-amber-50 text-amber-600' : 'bg-slate-100 text-slate-500'}`}>
                            {isFolder ? <Folder size={18} /> : <File size={16} />}
                          </div>
                          <span className="truncate max-w-xs sm:max-w-md">{item.name}</span>
                        </div>
                      </td>
                      <td className="py-4 px-6 text-slate-500 whitespace-nowrap">{isFolder ? 'Folder (cu tot conținutul)' : formatSize(item.size)}</td>
                      <td className="py-4 px-6 text-slate-400 whitespace-nowrap">{formatDateTime(item.deletedAt)}</td>
                      <td className="py-4 px-6 text-right whitespace-nowrap">
                        <div className="flex items-center justify-end gap-2">
                          <button onClick={() => restore(item)}
                            className="flex items-center gap-1.5 px-3 py-1.5 bg-blue-50 hover:bg-blue-100 text-blue-600 font-medium text-xs rounded-lg cursor-pointer">
                            <RotateCcw size={14} /> Restaurează
                          </button>
                          <button onClick={() => setConfirm(item)}
                            className="flex items-center gap-1.5 px-3 py-1.5 bg-red-50 hover:bg-red-100 text-red-600 font-medium text-xs rounded-lg cursor-pointer">
                            <XCircle size={14} /> Șterge definitiv
                          </button>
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

      {confirm && (
        <Modal title="Ștergere definitivă" icon={<XCircle size={20} />} onClose={() => setConfirm(null)}>
          <p className="text-sm text-slate-600 mb-5">
            „{confirm.name}” {confirm.type === 'folder' ? 'și tot conținutul lui vor fi șterse' : 'va fi șters'} definitiv, împreună cu toate versiunile, partajările și comentariile. Acțiunea nu poate fi anulată.
          </p>
          <div className="flex justify-end gap-2">
            <SecondaryButton onClick={() => setConfirm(null)}>Anulează</SecondaryButton>
            <PrimaryButton onClick={() => destroy(confirm)} className="!bg-red-600 hover:!bg-red-700">Șterge definitiv</PrimaryButton>
          </div>
        </Modal>
      )}
    </div>
  );
}

export default RecycleBin;
