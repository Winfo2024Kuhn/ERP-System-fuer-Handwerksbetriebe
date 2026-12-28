import { existsSync, mkdirSync, mkdtempSync, readdirSync, rmSync, symlinkSync, writeFileSync } from 'fs';
import { tmpdir } from 'os';
import { dirname, join } from 'path';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { raeumeAlteBuildDateienAuf } from './alteBuildDateien';

let ausgabe: string;

function lege(...pfade: string[]) {
  for (const pfad of pfade) {
    mkdirSync(dirname(join(ausgabe, pfad)), { recursive: true });
    writeFileSync(join(ausgabe, pfad), pfad);
  }
}
const da = (pfad: string) => existsSync(join(ausgabe, pfad));

beforeEach(() => { ausgabe = mkdtempSync(join(tmpdir(), 'erp-build-')); });
afterEach(() => { rmSync(ausgabe, { recursive: true, force: true }); });

describe('raeumeAlteBuildDateienAuf', () => {
  it('löscht alte Hash-Dateien und behält alles aus dem aktuellen Build', () => {
    lege('assets/index-ALT.js', 'assets/index-ALT.css', 'assets/index-NEU.js');

    expect(raeumeAlteBuildDateienAuf(ausgabe, ['index.html', 'assets/index-NEU.js'])).toBe(2);

    expect(readdirSync(join(ausgabe, 'assets'))).toEqual(['index-NEU.js']);
  });

  it('entfernt den PDF.js-Ordner einer alten Version samt leerer Unterordner', () => {
    lege('assets/pdfjs-1.0.0/wasm/a.wasm', 'assets/pdfjs-2.0.0/wasm/a.wasm');

    raeumeAlteBuildDateienAuf(ausgabe, ['assets/pdfjs-2.0.0/wasm/a.wasm']);

    expect(da('assets/pdfjs-1.0.0')).toBe(false);
    expect(da('assets/pdfjs-2.0.0/wasm/a.wasm')).toBe(true);
  });

  it('fasst Handy-App, Logos und index.html nicht an', () => {
    const fremd = ['zeiterfassung/assets/index-ALT.js', 'zeiterfassung/sw.js', 'firmenlogo_icon.png', 'index.html'];
    lege(...fremd, 'assets/index-ALT.js', 'assets/index-NEU.js');

    raeumeAlteBuildDateienAuf(ausgabe, ['assets/index-NEU.js']);

    expect(fremd.every(da)).toBe(true);
    expect(da('assets/index-ALT.js')).toBe(false);
  });

  it('löscht nichts, wenn der Build keine Dateien unter assets/ meldet', () => {
    lege('assets/index-ALT.js');

    expect(raeumeAlteBuildDateienAuf(ausgabe, ['index.html'])).toBe(0);

    expect(da('assets/index-ALT.js')).toBe(true);
  });

  it('kommt ohne vorhandenen assets-Ordner aus', () => {
    expect(raeumeAlteBuildDateienAuf(ausgabe, ['assets/index-NEU.js'])).toBe(0);
  });

  it('folgt keiner Verknüpfung aus dem Ordner hinaus', () => {
    lege('fremd/wichtig.txt', 'assets/index-NEU.js');
    symlinkSync(join(ausgabe, 'fremd'), join(ausgabe, 'assets/verweis'), 'junction');

    raeumeAlteBuildDateienAuf(ausgabe, ['assets/index-NEU.js']);

    expect(da('fremd/wichtig.txt')).toBe(true);
  });

  it('löscht nichts, wenn assets selbst eine Verknüpfung ist', () => {
    lege('fremd/wichtig.txt');
    symlinkSync(join(ausgabe, 'fremd'), join(ausgabe, 'assets'), 'junction');

    expect(raeumeAlteBuildDateienAuf(ausgabe, ['assets/index-NEU.js'])).toBe(0);

    expect(da('fremd/wichtig.txt')).toBe(true);
  });
});
