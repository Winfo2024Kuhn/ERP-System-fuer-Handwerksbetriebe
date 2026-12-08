/** Kennzeichen „n frühere Fassung(en)“ an einer Lohnabrechnung; ohne frühere Fassung nichts. */
export function FassungenMarke({ anzahl }: { anzahl?: number }) {
    if (!anzahl) return null;
    return (
        <span className="text-xs font-normal text-slate-500">
            {anzahl} {anzahl === 1 ? 'frühere Fassung' : 'frühere Fassungen'}
        </span>
    );
}
