import { useToast } from '../../components/ui/toast';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import { apiJson } from '../../lib/apiFehler';

export const POSITIONEN_API = '/api/positionen';

/** Aufgabe im Betrieb, z. B. Werkstattleiter; wird beim Mitarbeiter ausgewählt. */
export interface Position {
  id: number;
  name: string;
  beschreibung: string | null;
  anzahlMitarbeiter: number;
}

const FEHLER = 'Positionen konnten nicht geladen werden.';

/** Alle Positionen nach Name. Kleine Stammdatenliste, deshalb ohne Seiten. */
export const usePositionen = (aktiv = true) =>
  useGeladeneDaten<Position[]>(aktiv ? 'positionen' : null, (signal) => apiJson<Position[]>(POSITIONEN_API, { signal }, FEHLER), useToast().error, FEHLER);
