import { htmlToText } from '../../lib/htmlSanitizer';
import {
  KATEGORIE_LABEL,
  KATEGORIE_REIHENFOLGE,
  type DokumentTypOption,
  type EmailTemplate,
  type Kategorie
} from './typen';

/** Sucht ohne Groß/klein in Name, Dokumenttyp und Text der Vorlage. */
export function filtereVorlagen(
  vorlagen: EmailTemplate[],
  suche: string,
  dokumenttypLabel: (wert: string) => string
): EmailTemplate[] {
  if (!suche.trim()) return vorlagen;
  const q = suche.toLowerCase();
  return vorlagen.filter((tpl) => {
    const label = dokumenttypLabel(tpl.dokumentTyp).toLowerCase();
    return (
      tpl.name.toLowerCase().includes(q) ||
      label.includes(q) ||
      htmlToText(tpl.htmlBody).toLowerCase().includes(q)
    );
  });
}

/**
 * Vorlagen pro Kategorie gruppieren, Sortierung innerhalb der Gruppe per
 * Anzeigename. Jede Kategorie ist enthalten, leere blendet die Liste aus.
 */
export function gruppiereVorlagen(
  vorlagen: EmailTemplate[],
  dokumenttypKategorie: (wert: string) => Kategorie
): Map<Kategorie, EmailTemplate[]> {
  const groups = new Map<Kategorie, EmailTemplate[]>();
  for (const kat of KATEGORIE_REIHENFOLGE) groups.set(kat, []);
  for (const tpl of vorlagen) {
    const kat: Kategorie = tpl.kategorie ?? dokumenttypKategorie(tpl.dokumentTyp);
    const list = groups.get(kat) ?? [];
    list.push(tpl);
    groups.set(kat, list);
  }
  for (const list of groups.values()) {
    list.sort((a, b) => a.name.localeCompare(b.name, 'de'));
  }
  return groups;
}

/**
 * Dokumenttypen im Formular: beim Bearbeiten alle, bei einer neuen Vorlage nur
 * die freien plus den gerade gewählten, falls er schon belegt ist.
 */
export function dokumenttypenFuerFormular(
  vorlage: EmailTemplate,
  alle: DokumentTypOption[],
  frei: DokumentTypOption[],
  dokumenttypLabel: (wert: string) => string,
  dokumenttypKategorie: (wert: string) => Kategorie
): DokumentTypOption[] {
  if (vorlage.id) return alle;
  if (!vorlage.dokumentTyp || frei.some((d) => d.value === vorlage.dokumentTyp)) return [...frei];
  const kategorie = dokumenttypKategorie(vorlage.dokumentTyp);
  return [
    ...frei,
    {
      value: vorlage.dokumentTyp,
      label: dokumenttypLabel(vorlage.dokumentTyp),
      kategorie,
      kategorieLabel: KATEGORIE_LABEL[kategorie]
    }
  ];
}
