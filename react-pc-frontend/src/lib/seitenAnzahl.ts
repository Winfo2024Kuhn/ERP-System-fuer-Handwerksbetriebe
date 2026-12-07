/** Anzahl Seiten bei `gesamt` Einträgen; mindestens eine, auch bei leerer Liste. */
export const seitenAnzahl = (gesamt: number, seitenGroesse: number) => Math.max(1, Math.ceil(gesamt / seitenGroesse));
