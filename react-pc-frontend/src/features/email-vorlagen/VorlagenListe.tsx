import { useMemo, useState } from 'react';
import { FileText, Mail, Pencil, RotateCcw, Search, Trash2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { Input } from '../../components/ui/input';
import { cn } from '../../lib/utils';
import { htmlToText } from '../../lib/htmlSanitizer';
import { KATEGORIE_BADGE, KATEGORIE_LABEL, KATEGORIE_REIHENFOLGE, type EmailTemplate, type Kategorie } from './typen';
import { filtereVorlagen, gruppiereVorlagen } from './vorlagenFilter';

/* ─── Karte einer Vorlage in der Seitenleiste ─── */
function VorlageKarte({
  template,
  active,
  dokumenttypLabel,
  onSelect,
  onEdit,
  onDelete
}: {
  template: EmailTemplate;
  active: boolean;
  dokumenttypLabel: string;
  onSelect: () => void;
  /** Fehlt bei Nicht-Admins – dann gibt es keine Knöpfe zum Ändern. */
  onEdit?: () => void;
  onDelete?: () => void;
}) {
  const preview = htmlToText(template.htmlBody).trim();
  return (
    <div
      className={cn(
        'group relative p-3 rounded-lg cursor-pointer motion-safe:transition-colors border',
        active
          ? 'bg-rose-50 border-rose-200 shadow-sm'
          : 'bg-white border-slate-100 hover:border-slate-200 hover:shadow-sm'
      )}
      onClick={onSelect}
    >
      <div className="flex items-start gap-2.5">
        <div className={cn('flex-shrink-0 mt-0.5', active ? 'text-rose-600' : 'text-slate-400')}>
          <Mail className="w-4 h-4" />
        </div>
        <div className="flex-1 min-w-0">
          <p className={cn('text-sm font-medium truncate', active ? 'text-rose-900' : 'text-slate-900')}>
            {template.name || dokumenttypLabel}
          </p>
          <p className="text-xs text-slate-400 line-clamp-1 mt-0.5">{preview || 'Leer'}</p>
          <div className="flex flex-wrap gap-1 mt-1.5">
            <span className="text-[10px] px-1.5 py-0.5 rounded bg-white text-slate-500 border border-slate-100">
              {dokumenttypLabel}
            </span>
            {template.aktiv === false && (
              <span className="text-[10px] px-1.5 py-0.5 rounded bg-slate-100 text-slate-400">
                inaktiv
              </span>
            )}
          </div>
        </div>
        {onEdit && onDelete && (
          <div
            className={cn(
              'flex items-center gap-0.5 flex-shrink-0 transition-opacity',
              active ? 'opacity-100' : 'opacity-0 group-hover:opacity-100'
            )}
          >
            <button
              type="button"
              className="p-1 rounded text-slate-400 hover:text-rose-600 hover:bg-rose-50 transition-colors"
              onClick={(event) => {
                event.stopPropagation();
                onEdit();
              }}
              title="Bearbeiten"
              aria-label={`Vorlage „${template.name || dokumenttypLabel}“ bearbeiten`}
            >
              <Pencil className="w-3.5 h-3.5" />
            </button>
            <button
              type="button"
              className="p-1 rounded text-slate-400 hover:text-red-600 hover:bg-red-50 transition-colors"
              onClick={(event) => {
                event.stopPropagation();
                onDelete();
              }}
              title="Löschen"
              aria-label={`Vorlage „${template.name || dokumenttypLabel}“ löschen`}
            >
              <Trash2 className="w-3.5 h-3.5" />
            </button>
          </div>
        )}
      </div>
    </div>
  );
}

/* ─── Seitenleiste: Suche, Vorlagen nach Kategorie, Hinweis ─── */
export function VorlagenListe({
  templates,
  aktiveVorlage,
  bearbeitet,
  ladeFehler,
  onNeuLaden,
  dokumenttypLabel,
  dokumenttypKategorie,
  onSelect,
  onEdit,
  onDelete
}: {
  templates: EmailTemplate[];
  aktiveVorlage: EmailTemplate | null;
  /** Solange das Formular offen ist, ist keine Karte hervorgehoben. */
  bearbeitet: boolean;
  /** Das letzte Laden ist gescheitert: eine leere Liste heißt dann nicht „keine Vorlagen“. */
  ladeFehler: boolean;
  onNeuLaden: () => void;
  dokumenttypLabel: (wert: string) => string;
  dokumenttypKategorie: (wert: string) => Kategorie;
  onSelect: (template: EmailTemplate) => void;
  /** Fehlen bei Nicht-Admins. */
  onEdit?: (template: EmailTemplate) => void;
  onDelete?: (template: EmailTemplate) => void;
}) {
  const [searchQuery, setSearchQuery] = useState('');

  const filteredTemplates = useMemo(
    () => filtereVorlagen(templates, searchQuery, dokumenttypLabel),
    [templates, searchQuery, dokumenttypLabel]
  );

  const groupedTemplates = useMemo(
    () => gruppiereVorlagen(filteredTemplates, dokumenttypKategorie),
    [filteredTemplates, dokumenttypKategorie]
  );

  return (
    <div className="space-y-3">
      <Card className="p-4 border-rose-100 shadow-lg">
        <div className="flex items-center justify-between mb-3">
          <div>
            <p className="text-xs uppercase tracking-wide text-slate-500">Übersicht</p>
            <h4 className="text-base font-semibold text-slate-900">
              Vorlagen
              {templates.length > 0 && (
                <span className="ml-2 text-xs font-normal px-1.5 py-0.5 rounded-full bg-rose-50 text-rose-600">
                  {templates.length}
                </span>
              )}
            </h4>
          </div>
        </div>

        {templates.length > 3 && (
          <div className="relative mb-3">
            <Search className="absolute left-2.5 top-1/2 -translate-y-1/2 w-3.5 h-3.5 text-slate-400" />
            <Input
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Vorlage suchen…"
              className="pl-8 h-8 text-sm"
            />
          </div>
        )}

        {filteredTemplates.length === 0 ? (
          <div className="py-8 text-center">
            <FileText className="w-10 h-10 text-slate-200 mx-auto mb-2" />
            <p className="text-sm text-slate-400">
              {templates.length > 0
                ? 'Keine Treffer.'
                : ladeFehler
                  ? 'Mailtexte konnten nicht geladen werden.'
                  : 'Noch keine Vorlagen.'}
            </p>
            {templates.length === 0 && ladeFehler && (
              <Button variant="outline" size="sm" className="mt-3" onClick={onNeuLaden}>
                <RotateCcw className="w-4 h-4" /> Erneut laden
              </Button>
            )}
          </div>
        ) : (
          <div className="space-y-4 max-h-[calc(100vh-340px)] overflow-y-auto pr-1">
            {KATEGORIE_REIHENFOLGE.map((kat) => {
              const list = groupedTemplates.get(kat) ?? [];
              if (list.length === 0) return null;
              return (
                <div key={kat} className="space-y-1.5">
                  <div className="flex items-center gap-2 px-1">
                    <span
                      className={cn(
                        'text-[10px] uppercase tracking-wide font-semibold px-1.5 py-0.5 rounded',
                        KATEGORIE_BADGE[kat]
                      )}
                    >
                      {KATEGORIE_LABEL[kat]}
                    </span>
                    <span className="text-[10px] text-slate-400">
                      {list.length}
                    </span>
                  </div>
                  {list.map((template) => (
                    <VorlageKarte
                      key={template.id}
                      template={template}
                      active={String(aktiveVorlage?.id) === String(template.id) && !bearbeitet}
                      dokumenttypLabel={dokumenttypLabel(template.dokumentTyp)}
                      onSelect={() => onSelect(template)}
                      onEdit={onEdit ? () => onEdit(template) : undefined}
                      onDelete={onDelete ? () => onDelete(template) : undefined}
                    />
                  ))}
                </div>
              );
            })}
          </div>
        )}
      </Card>

      {/* Hint Card */}
      <Card className="p-4 border-slate-100 bg-slate-50/50 shadow-sm">
        <div className="flex gap-2">
          <RotateCcw className="w-4 h-4 text-slate-400 mt-0.5 flex-shrink-0" />
          <div className="text-xs text-slate-600 space-y-1">
            <p className="font-medium text-slate-700">Wie funktioniert das?</p>
            <p>
              Pro Dokumenttyp (Rechnung, Anfrage, Auftrag …) kannst du genau eine
              E-Mail-Vorlage hinterlegen. Beim Versand werden Platzhalter wie{' '}
              <code className="px-1 bg-white rounded text-rose-700">{'{{KUNDENNAME}}'}</code>{' '}
              automatisch durch die echten Daten ersetzt.
            </p>
          </div>
        </div>
      </Card>
    </div>
  );
}
