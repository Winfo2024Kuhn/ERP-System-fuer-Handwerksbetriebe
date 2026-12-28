import { lstatSync, readdirSync, rmSync } from 'fs';
import { join } from 'path';
import type { Plugin } from 'vite';

/** Gehört allein dem PC-Build. Feste Dateien (Logos, Bilder) liegen über `public/` daneben, nie hier drin. */
const BUILD_ORDNER = 'assets';

/**
 * Löscht unter `assets/` alles, was nicht aus dem aktuellen Build stammt, und gibt die Zahl der
 * gelöschten Dateien zurück. `emptyOutDir` geht nicht: Es würde auch `zeiterfassung/` leeren.
 */
export function raeumeAlteBuildDateienAuf(ausgabeOrdner: string, buildDateien: Iterable<string>): number {
  const aktuell = new Set(buildDateien);
  const wurzel = join(ausgabeOrdner, BUILD_ORDNER);
  if (!lstatSync(wurzel, { throwIfNoEntry: false })?.isDirectory() || ![...aktuell].some(datei => datei.startsWith(`${BUILD_ORDNER}/`))) return 0;

  let geloescht = 0;
  /** Gibt zurück, ob im Ordner noch etwas liegt. */
  const raeumeOrdner = (relativ: string): boolean => {
    let belegt = false;
    for (const eintrag of readdirSync(join(ausgabeOrdner, relativ), { withFileTypes: true })) {
      const pfad = `${relativ}/${eintrag.name}`;
      if (eintrag.isDirectory() ? raeumeOrdner(pfad) : aktuell.has(pfad)) {
        belegt = true;
        continue;
      }
      if (!eintrag.isDirectory()) geloescht++;
      rmSync(join(ausgabeOrdner, pfad), { recursive: true });
    }
    return belegt;
  };
  raeumeOrdner(BUILD_ORDNER);
  return geloescht;
}

/** Räumt erst nach dem Schreiben auf: Bricht der Build vorher ab, bleibt der alte Stand vollständig. */
export function alteBuildDateienAufraeumen(): Plugin {
  return {
    name: 'alte-build-dateien-aufraeumen',
    apply: 'build',
    writeBundle(optionen, bundle) {
      if (!optionen.dir) return;
      const anzahl = raeumeAlteBuildDateienAuf(optionen.dir, Object.keys(bundle));
      if (anzahl > 0) this.info(`${anzahl} Dateien früherer Builds unter ${BUILD_ORDNER}/ gelöscht`);
    },
  };
}
