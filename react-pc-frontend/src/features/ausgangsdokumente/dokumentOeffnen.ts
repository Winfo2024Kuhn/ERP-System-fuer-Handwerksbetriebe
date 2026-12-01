import { aktuellerStandUrl, type EditorKontext } from '../../components/dokument/staende/standFormat';

/**
 * Öffnet ein Ausgangsdokument im Dokumenteditor (neuer Tab), wie „Öffnen (neuer Tab)“ im Aktionsmenü.
 * Liefert `false`, wenn der Browser den Tab blockt (z. B. weil er erst nach einer Server-Antwort aufgeht).
 */
export function oeffneDokumentImEditor(dokumentId: number, kontext: EditorKontext): boolean {
    return window.open(aktuellerStandUrl(dokumentId, kontext), '_blank') != null;
}
