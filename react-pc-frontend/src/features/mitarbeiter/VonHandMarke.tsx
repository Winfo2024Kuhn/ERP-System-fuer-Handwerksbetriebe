/** Status einer Lohnabrechnung, die jemand von Hand nachgetragen hat (nicht aus der E-Mail des Steuerberaters). */
export const STATUS_VON_HAND = 'VON_HAND';

/** Dezente Kennzeichnung „Von Hand nachgetragen“; bei allen anderen Status nichts. */
export function VonHandMarke({ status }: { status: string }) {
    if (status !== STATUS_VON_HAND) return null;
    return <span className="shrink-0 rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-600">Von Hand nachgetragen</span>;
}
