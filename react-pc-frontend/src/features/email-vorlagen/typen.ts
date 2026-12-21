export type Kategorie = 'DOKUMENT' | 'MAHNWESEN' | 'WEBSITE' | 'SYSTEM';

/** Das Backend lässt nur Admins Mailtexte anlegen, ändern und löschen (403 für alle anderen). */
export const NUR_ADMINS_HINWEIS = 'Nur Admins können Mailtexte ändern.';

export interface EmailTemplate {
  id?: number | string;
  dokumentTyp: string;
  kategorie?: Kategorie;
  name: string;
  subjectTemplate: string;
  htmlBody: string;
  aktiv?: boolean;
}

export interface DokumentTypOption {
  value: string;
  label: string;
  kategorie?: Kategorie;
  kategorieLabel?: string;
}

export interface PlaceholderDef {
  token: string;
  label: string;
}

/* Reihenfolge der Kategorien in der UI — bewusst hartkodiert, damit
   "Dokumente" oben stehen (die mit Abstand häufigsten Vorlagen) und
   "System" als generischer Sammeltopf unten. */
export const KATEGORIE_REIHENFOLGE: Kategorie[] = ['DOKUMENT', 'MAHNWESEN', 'WEBSITE', 'SYSTEM'];

export const KATEGORIE_LABEL: Record<Kategorie, string> = {
  DOKUMENT: 'Dokumente',
  MAHNWESEN: 'Mahnwesen',
  WEBSITE: 'Webseite & Anfragen',
  SYSTEM: 'System'
};

/* Tonal subtile Badges pro Kategorie — strikt innerhalb der von
   FRONTEND_UI.md vorgeschriebenen rose/slate-Palette. Unterscheidung der
   vier Gruppen ueber Saettigung/Helligkeit, nicht ueber Farbton. */
export const KATEGORIE_BADGE: Record<Kategorie, string> = {
  DOKUMENT: 'bg-rose-50 text-rose-700 border border-rose-100',
  MAHNWESEN: 'bg-slate-100 text-slate-700 border border-slate-200',
  WEBSITE: 'bg-rose-100 text-rose-800 border border-rose-200',
  SYSTEM: 'bg-slate-50 text-slate-500 border border-slate-100'
};

export function emptyTemplate(dokumentTyp = 'RECHNUNG'): EmailTemplate {
  return {
    dokumentTyp,
    name: '',
    subjectTemplate: '',
    htmlBody: '<p>Sehr geehrte Damen und Herren,</p><p><br></p><p>...</p>',
    aktiv: true
  };
}
