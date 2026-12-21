import { useCallback, useMemo, useState } from 'react';
import { Lock, Mail, Plus } from 'lucide-react';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { PageLayout } from '../components/layout/PageLayout';
import { InfoAbschnitt, InfoButton } from '../components/ui/info-button';
import { useOptionalAuth } from '../auth/AuthContext';
import { emptyTemplate, NUR_ADMINS_HINWEIS, type Kategorie } from '../features/email-vorlagen/typen';
import { useEmailVorlagen } from '../features/email-vorlagen/useEmailVorlagen';
import { dokumenttypenFuerFormular } from '../features/email-vorlagen/vorlagenFilter';
import { VorlagenListe } from '../features/email-vorlagen/VorlagenListe';
import { VorlageFormular } from '../features/email-vorlagen/VorlageFormular';
import { VorlageAnsicht } from '../features/email-vorlagen/VorlageAnsicht';

export default function EmailTextvorlagenEditor() {
  const darfAendern = useOptionalAuth()?.isAdmin ?? false;
  const {
    templates,
    ladeFehler,
    neuLaden,
    selectedId,
    setSelectedId,
    editing,
    setEditing,
    dokumenttypOptions,
    placeholders,
    saveTemplate,
    deleteTemplate
  } = useEmailVorlagen();
  const [useSampleData, setUseSampleData] = useState(true);

  const dokumenttypLabel = useCallback(
    (value: string) => dokumenttypOptions.find((option) => option.value === value)?.label || value,
    [dokumenttypOptions]
  );

  const dokumenttypKategorie = useCallback(
    (value: string): Kategorie =>
      (dokumenttypOptions.find((option) => option.value === value)?.kategorie ?? 'SYSTEM'),
    [dokumenttypOptions]
  );

  const activeTemplate = useMemo(
    () => templates.find((tpl) => String(tpl.id) === String(selectedId)) || null,
    [templates, selectedId]
  );

  const usedDokumentTypen = useMemo(
    () => new Set(templates.map((tpl) => tpl.dokumentTyp)),
    [templates]
  );

  const availableDokumentTypenForNew = dokumenttypOptions.filter(
    (option) => !usedDokumentTypen.has(option.value)
  );

  const startNewTemplate = () => {
    const firstFree = availableDokumentTypenForNew[0]?.value || dokumenttypOptions[0]?.value || 'RECHNUNG';
    setEditing(emptyTemplate(firstFree));
    setSelectedId(null);
  };

  return (
    <PageLayout
      ribbonCategory="Kommunikation"
      title="Mailtexte für Dokumente"
      subtitle="Vorlagen für den Text, der beim Versand von Angeboten, Rechnungen, Mahnungen usw. in die E-Mail kommt – auch für die automatische Antwort auf Anfragen von der Webseite."
      titelInfo={
        <InfoButton titel="Mailtexte für Dokumente">
          <InfoAbschnitt titel="Was passiert im Hintergrund?">
            <p>Diese Texte werden automatisch in die E-Mail eingesetzt, wenn du ein Angebot, eine Rechnung, eine Mahnung o. Ä. verschickst. Pro Dokumenttyp gibt es genau einen Text; Platzhalter wie Kundenname oder Betrag füllt das Programm beim Versand aus.</p>
          </InfoAbschnitt>
          <InfoAbschnitt titel="Was bewirkt das?">
            <p>Änderungen gelten für alle künftigen Mails. Bereits verschickte Mails bleiben unverändert. Nur Admins können die Texte ändern.</p>
          </InfoAbschnitt>
        </InfoButton>
      }
      actions={
        darfAendern ? (
          <Button
            size="sm"
            className="bg-rose-600 text-white border border-rose-600 hover:bg-rose-700"
            onClick={startNewTemplate}
            disabled={availableDokumentTypenForNew.length === 0}
            title={
              availableDokumentTypenForNew.length === 0
                ? 'Für jeden Dokumenttyp existiert bereits eine Vorlage.'
                : undefined
            }
          >
            <Plus className="w-4 h-4" /> Neue Vorlage
          </Button>
        ) : (
          <p className="flex items-center gap-1.5 text-sm text-slate-500">
            <Lock className="w-4 h-4" aria-hidden="true" />
            {NUR_ADMINS_HINWEIS}
          </p>
        )
      }
    >
      <div className="grid grid-cols-1 lg:grid-cols-[280px_1fr] xl:grid-cols-[320px_1fr] gap-6">
        <VorlagenListe
          templates={templates}
          aktiveVorlage={activeTemplate}
          bearbeitet={Boolean(editing)}
          ladeFehler={ladeFehler}
          onNeuLaden={neuLaden}
          dokumenttypLabel={dokumenttypLabel}
          dokumenttypKategorie={dokumenttypKategorie}
          onSelect={(template) => {
            setSelectedId(template.id ?? null);
            setEditing(null);
          }}
          onEdit={darfAendern ? (template) => setEditing({ ...template }) : undefined}
          onDelete={darfAendern ? deleteTemplate : undefined}
        />

        {/* Main */}
        <div>
          {editing && darfAendern ? (
            <VorlageFormular
              template={editing}
              onChange={(tpl) => setEditing(tpl)}
              onSave={saveTemplate}
              onCancel={() => setEditing(null)}
              dokumenttypOptions={dokumenttypenFuerFormular(
                editing,
                dokumenttypOptions,
                availableDokumentTypenForNew,
                dokumenttypLabel,
                dokumenttypKategorie
              )}
              placeholders={placeholders}
              isNew={!editing.id}
            />
          ) : activeTemplate ? (
            <VorlageAnsicht
              template={activeTemplate}
              dokumenttypLabel={dokumenttypLabel(activeTemplate.dokumentTyp)}
              kategorie={activeTemplate.kategorie ?? dokumenttypKategorie(activeTemplate.dokumentTyp)}
              useSampleData={useSampleData}
              onToggleSample={() => setUseSampleData((v) => !v)}
              onEdit={darfAendern ? () => setEditing({ ...activeTemplate }) : undefined}
              onDelete={darfAendern ? () => deleteTemplate(activeTemplate) : undefined}
            />
          ) : (
            <Card className="p-16 text-center border-dashed border-slate-200 shadow-inner">
              <Mail className="w-12 h-12 text-slate-200 mx-auto mb-3" />
              <p className="text-slate-500">
                {darfAendern
                  ? 'Wähle eine Vorlage aus oder erstelle eine neue.'
                  : 'Wähle eine Vorlage aus.'}
              </p>
            </Card>
          )}
        </div>
      </div>
    </PageLayout>
  );
}
