import { formatDecimalInput } from '../../../lib/numberInput';

/** Maß fürs Eingabefeld, auf eine Stelle nach dem Komma: „12,5“. */
export const massText = (zahl: number) => formatDecimalInput(Math.round(zahl * 10) / 10);
