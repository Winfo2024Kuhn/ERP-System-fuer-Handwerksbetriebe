import { useState } from 'react';
import { Pencil, Trash2 } from 'lucide-react';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { loescheMaterial } from './zeugnisApi';
import type { Zeile } from './zeugnisTypen';

const KNOPF = 'rounded-lg p-2 text-slate-500 transition-colors hover:bg-rose-50 hover:text-rose-600 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:cursor-not-allowed disabled:opacity-40';

/** „Bearbeiten“ und „Löschen“ an einem Material, das von Hand eingetragen wurde. */
export function MaterialAktionen({ zeile, onBearbeiten, onGeloescht }: { zeile: Zeile; onBearbeiten: () => void; onGeloescht: () => void }) {
    const confirm = useConfirm();
    const toast = useToast();
    const [loescht, setLoescht] = useState(false);
    const name = `Material „${zeile.bezeichnung}“`;

    const loesche = async () => {
        if (!await confirm({
            title: 'Material löschen?', message: `${name} verschwindet aus dem Zeugnis, samt Zuordnung zu einer Position.`,
            confirmLabel: 'Löschen', cancelLabel: 'Abbrechen', variant: 'danger', standardFokus: 'abbrechen',
        })) return;
        setLoescht(true);
        try {
            await loescheMaterial(zeile.id);
            toast.success(`${name} gelöscht.`);
            onGeloescht();
        } catch (err) {
            toast.error(fehlerText(err, 'Das Material konnte nicht gelöscht werden.'));
        } finally {
            setLoescht(false);
        }
    };

    return (
        <div className="-mr-2 -mt-1 flex shrink-0">
            <button type="button" onClick={onBearbeiten} disabled={loescht} aria-label={`${name} bearbeiten`} title="Bearbeiten" className={KNOPF}>
                <Pencil className="h-4 w-4" aria-hidden="true" />
            </button>
            <button type="button" onClick={() => void loesche()} disabled={loescht} aria-label={`${name} löschen`} title="Löschen" className={KNOPF}>
                <Trash2 className="h-4 w-4" aria-hidden="true" />
            </button>
        </div>
    );
}
