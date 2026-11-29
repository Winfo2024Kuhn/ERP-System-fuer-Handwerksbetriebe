/** Feste Schlüssel und ids der Kostenzeilen in Schritt 2. Ohne React, einzeln getestet. */

/** Zeile der Abschreibung im BWA-Modus; der Abschreibungs-Hinweis springt in ihr Betragsfeld. */
export const ABSCHREIBUNG_SCHLUESSEL = 'BWA:ABSCHREIBUNG';

/** Kostengruppen, von denen der Server einen gebuchten Privatanteil abzieht. */
const MIT_PRIVATANTEIL = new Set(['BWA:FAHRZEUG', 'BWA:BUERO_TELEFON']);

export const hatPrivatanteil = (schluessel: string): boolean => MIT_PRIVATANTEIL.has(schluessel);

/** id des Betragsfelds einer Zeile (der Schlüssel enthält „:“, deshalb ersetzt). */
export const betragFeldId = (schluessel: string): string => `gemeinkosten-betrag-${schluessel.replace(/[^A-Za-z0-9_-]/g, '-')}`;
