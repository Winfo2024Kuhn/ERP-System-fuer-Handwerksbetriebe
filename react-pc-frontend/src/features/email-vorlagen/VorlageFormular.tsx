import { useRef, useState } from 'react';
import { Save, X } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select-custom';
import { cn } from '../../lib/utils';
import { TiptapEditor } from '../../components/TiptapEditor';
import type { DokumentTypOption, EmailTemplate, PlaceholderDef } from './typen';

/* ─── Formular: Vorlage anlegen oder bearbeiten ─── */
export function VorlageFormular({
  template,
  onChange,
  onSave,
  onCancel,
  dokumenttypOptions,
  placeholders,
  isNew
}: {
  template: EmailTemplate;
  onChange: (next: EmailTemplate) => void;
  onSave: (tpl: EmailTemplate) => void;
  onCancel: () => void;
  dokumenttypOptions: DokumentTypOption[];
  placeholders: PlaceholderDef[];
  isNew: boolean;
}) {
  const editorRef = useRef<{
    chain: () => { focus: () => { insertContent: (content: string) => { run: () => void } } };
  } | null>(null);

  const subjectInputRef = useRef<HTMLInputElement | null>(null);
  const [insertTarget, setInsertTarget] = useState<'subject' | 'body'>('body');

  const insertPlaceholder = (token: string) => {
    if (insertTarget === 'subject') {
      const input = subjectInputRef.current;
      if (input) {
        const start = input.selectionStart ?? template.subjectTemplate.length;
        const end = input.selectionEnd ?? template.subjectTemplate.length;
        const next =
          template.subjectTemplate.substring(0, start) +
          token +
          template.subjectTemplate.substring(end);
        onChange({ ...template, subjectTemplate: next });
        requestAnimationFrame(() => {
          input.focus();
          const pos = start + token.length;
          input.setSelectionRange(pos, pos);
        });
      } else {
        onChange({ ...template, subjectTemplate: (template.subjectTemplate || '') + token });
      }
      return;
    }
    if (editorRef.current) {
      editorRef.current.chain().focus().insertContent(token).run();
    } else {
      onChange({ ...template, htmlBody: (template.htmlBody || '') + token });
    }
  };

  return (
    <Card className="border-rose-100 shadow-lg overflow-hidden">
      <div className="px-6 py-4 border-b border-slate-100 bg-slate-50/50">
        <div className="flex items-center justify-between">
          <div>
            <p className="text-xs uppercase tracking-wide text-slate-500">
              {isNew ? 'Neue E-Mail-Vorlage' : 'Vorlage bearbeiten'}
            </p>
            <h3 className="text-lg font-semibold text-slate-900">
              {template.name || 'Unbenannt'}
            </h3>
          </div>
          <div className="flex gap-2">
            <Button
              size="sm"
              className="bg-rose-600 text-white border border-rose-600 hover:bg-rose-700"
              onClick={() => onSave(template)}
            >
              <Save className="w-4 h-4" /> Speichern
            </Button>
            <Button variant="outline" size="sm" onClick={onCancel}>
              <X className="w-4 h-4" /> Abbrechen
            </Button>
          </div>
        </div>
      </div>

      <div className="p-6 space-y-5">
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
          <div className="space-y-2">
            <Label htmlFor="email-template-name">Anzeigename</Label>
            <Input
              id="email-template-name"
              value={template.name}
              onChange={(event) => onChange({ ...template, name: event.target.value })}
              placeholder="z. B. Schlussrechnung Kurzfassung"
            />
          </div>

          <div className="space-y-2">
            <Label htmlFor="email-template-doktyp">Dokumenttyp</Label>
            <Select
              value={template.dokumentTyp}
              onChange={(value) => {
                const opt = dokumenttypOptions.find((o) => o.value === value);
                onChange({
                  ...template,
                  dokumentTyp: value,
                  // Kategorie folgt dem Dokumenttyp — manueller Override im UI
                  // ist nicht vorgesehen, sonst zerfaellt die Gruppierung.
                  kategorie: opt?.kategorie ?? template.kategorie
                });
              }}
              options={dokumenttypOptions.map((option) => ({
                value: option.value,
                label: option.kategorieLabel
                  ? `${option.label} — ${option.kategorieLabel}`
                  : option.label
              }))}
              placeholder="Dokumenttyp wählen"
            />
            <p className="text-xs text-slate-400">
              Pro Dokumenttyp kann genau eine aktive Vorlage existieren.
            </p>
          </div>
        </div>

        {/* Subject */}
        <div className="space-y-2">
          <Label htmlFor="email-template-subject">Betreff</Label>
          <Input
            id="email-template-subject"
            ref={subjectInputRef}
            value={template.subjectTemplate}
            onChange={(event) => onChange({ ...template, subjectTemplate: event.target.value })}
            onFocus={() => setInsertTarget('subject')}
            placeholder="z. B. Rechnung: (BV: {{BAUVORHABEN}}) Rechnungsnummer: {{DOKUMENTNUMMER}}"
          />
        </div>

        {/* Placeholder bar */}
        <div className="bg-rose-50 border border-rose-100 rounded-lg px-3 py-2 flex flex-wrap items-center gap-2">
          <span className="text-xs text-rose-600 font-semibold uppercase tracking-wide">
            Platzhalter einfügen in:
          </span>
          <div className="inline-flex rounded border border-rose-200 overflow-hidden text-xs">
            <button
              type="button"
              className={cn(
                'px-2 py-1',
                insertTarget === 'subject'
                  ? 'bg-rose-600 text-white'
                  : 'bg-white text-rose-700 hover:bg-rose-100'
              )}
              onClick={() => setInsertTarget('subject')}
            >
              Betreff
            </button>
            <button
              type="button"
              className={cn(
                'px-2 py-1 border-l border-rose-200',
                insertTarget === 'body'
                  ? 'bg-rose-600 text-white'
                  : 'bg-white text-rose-700 hover:bg-rose-100'
              )}
              onClick={() => setInsertTarget('body')}
            >
              Nachricht
            </button>
          </div>
          <div className="w-px h-5 bg-rose-200 mx-1" />
          {placeholders.map((placeholder) => (
            <Button
              key={placeholder.token}
              variant="outline"
              size="sm"
              className="bg-white border-rose-200 text-rose-700 hover:bg-rose-100 h-7 text-xs"
              onClick={() => insertPlaceholder(placeholder.token)}
              title={placeholder.label}
            >
              {placeholder.token.replace(/[{}]/g, '')}
            </Button>
          ))}
        </div>

        {/* Editor */}
        <div className="space-y-2">
          <Label>Nachricht (HTML)</Label>
          <div onFocus={() => setInsertTarget('body')}>
            <TiptapEditor
              value={template.htmlBody}
              onChange={(html) => onChange({ ...template, htmlBody: html })}
              emailButtons
              onEditorReady={(editor) => {
                editorRef.current = editor;
              }}
            />
          </div>
          <p className="text-xs text-slate-400">
            Tipp: Klicken Sie auf einen Platzhalter-Button, um ihn an der Cursor-Position
            einzufügen. Über „Button“ in der Werkzeugleiste fügen Sie einen auffälligen
            Link-Button ein, z. B. zur Google-Bewertung.
          </p>
        </div>

        {/* Aktiv-Schalter */}
        <label className="inline-flex items-center gap-2 text-sm text-slate-700 cursor-pointer">
          <input
            type="checkbox"
            className="w-4 h-4 accent-rose-600"
            checked={template.aktiv !== false}
            onChange={(event) => onChange({ ...template, aktiv: event.target.checked })}
          />
          Vorlage aktiv (wird beim Versand verwendet)
        </label>
      </div>
    </Card>
  );
}
