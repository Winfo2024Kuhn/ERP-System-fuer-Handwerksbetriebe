/** Länger wartet niemand auf die KI, danach kommen die Felder zum Selbsteintragen. */
export const LESE_GRENZE_MS = 90_000;

/** Was beim Warten dasteht. Ohne KI liest das Programm nur E-Rechnungen. */
export const leseText = (kiAktiv: boolean) => kiAktiv ? 'Analysiere Datei mit KI …' : 'Datei wird gelesen …';
