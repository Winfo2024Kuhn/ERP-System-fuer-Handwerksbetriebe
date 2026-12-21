# Drittanbieter-Lizenzen / Third-Party Licenses

Dieses Projekt verwendet die folgenden Open-Source-Bibliotheken. Wir danken den jeweiligen
Autoren und Communities für ihre Arbeit. Die Lizenzbedingungen der einzelnen Bibliotheken
sind unten aufgeführt und müssen bei Weitergabe der Software beachtet werden.

---

## Java Backend

| Bibliothek | Version | Lizenz | Quelle |
|---|---|---|---|
| Spring Boot (Data JPA, Web, Security, Validation, DevTools, Test) | 4.1.2 | Apache License 2.0 | https://spring.io/projects/spring-boot |
| Mustang Project – Library | 2.26.0 | Apache License 2.0 | https://www.mustangproject.org/ |
| Mustang Project – Validator | 2.26.0 | Apache License 2.0 | https://www.mustangproject.org/ |
| veraPDF (über Mustang Validator) | 1.30.2 | GPL 3.0+ / MPL 2.0+ (wahlweise; hier MPL 2.0) | https://verapdf.org/ |
| Saxon-HE (über Mustang Library) | 12.10 | Mozilla Public License 2.0 | https://www.saxonica.com/ |
| Mozilla Rhino (über Mustang Validator) | 1.7.15.1 | Mozilla Public License 2.0 | https://github.com/mozilla/rhino |
| ph-schematron (über Mustang Validator) | 8.0.6 | Apache License 2.0 | https://github.com/phax/ph-schematron |
| PostgreSQL JDBC Driver (pgJDBC) | (managed) | BSD 2-Clause License | https://jdbc.postgresql.org/ |
| Project Lombok | 1.18.48 | MIT License | https://projectlombok.org/ |
| Flyway (Core) | (managed) | Apache License 2.0 | https://flywaydb.org/ |
| Jakarta Mail | 2.0.1 | EPL 2.0 / GPL 2.0 mit Classpath Exception | https://eclipse-ee4j.github.io/mail/ |
| Jakarta Activation | 2.0.1 | EDL 1.0 (BSD 3-Clause) | https://eclipse-ee4j.github.io/jaf/ |
| jsoup | 1.23.2 | MIT License | https://jsoup.org/ |
| Apache PDFBox | 3.0.2 | Apache License 2.0 | https://pdfbox.apache.org/ |
| OpenPDF | 3.0.5 | LGPL 2.1 / MPL 2.0 | https://github.com/LibrePDF/OpenPDF |
| Apache Commons Text | 1.10.0 | Apache License 2.0 | https://commons.apache.org/proper/commons-text/ |
| Google ZXing (Core, JavaSE) | 3.5.3 | Apache License 2.0 | https://github.com/zxing/zxing |
| OpenCV (OpenPnP Wrapper) | 4.9.0-0 | Apache 2.0 (Wrapper), BSD 3-Clause (OpenCV) | https://github.com/openpnp/opencv |
| H2 Database *(nur Test)* | (managed) | EPL 1.0 / MPL 2.0 | https://h2database.com/ |
| Awaitility *(nur Test)* | (managed) | Apache License 2.0 | https://github.com/awaitility/awaitility |

## Übernommene Standards (kein Programmcode)

| Werk | Version | Lizenz | Quelle | Verwendung |
|---|---|---|---|---|
| ISO 20022 XML-Schema `pain.001.001.09` (CustomerCreditTransferInitiationV09), Registration Authority ISO 20022 (SWIFT) | erzeugt 14.02.2019 | frei veröffentlichter Standard (ISO 20022 Message Definitions, unverändert übernommen) | https://www.iso20022.org/sites/default/files/documents/messages/pain/schemas/pain.001.001.09.xsd | `src/main/resources/sepa/pain.001.001.09.xsd`: Prüfung der SEPA-Sammelüberweisung vor dem Download (`service/sammelueberweisung/SepaSchemaPruefung`) |

## Übernommene Regeln (kein Programmcode)

| Werk | Version | Lizenz | Quelle | Verwendung |
|---|---|---|---|---|
| humanizer-de (Claude-Skill), © 2026 Martin Moeller, Teile © 2025 Siqi Chen (blader/humanizer) | 5.28.2 | MIT License | https://github.com/blader/humanizer (Original), Autor: https://martin-moeller.biz | Schreibregeln der E-Mail-KI in eigener Kurzfassung (`service/emailki/KiSchreibregeln`, `util/GedankenstrichBereinigung`) |

Übernommen sind nur die Regeln in eigenen Worten (z. B. „keine Gedankenstriche als Satzzeichen“,
„keine KI-Floskeln“, „Zahlen und Namen exakt übernehmen“), keine Texte aus dem Musterkatalog. Dessen
aus der Wikipedia übernommene Teile („Anzeichen für KI-generierte Inhalte“, „Signs of AI writing“)
stehen unter CC BY-SA 4.0 und sind hier nicht enthalten.

## React PC-Frontend

| Bibliothek | Version | Lizenz | Quelle |
|---|---|---|---|
| React | ^19.2.0 | MIT License | https://react.dev/ |
| React DOM | ^19.2.0 | MIT License | https://react.dev/ |
| React Router DOM | ^7.10.1 | MIT License | https://reactrouter.com/ |
| @dnd-kit/core | ^6.3.1 | MIT License | https://dndkit.com/ |
| @dnd-kit/sortable | ^10.0.0 | MIT License | https://dndkit.com/ |
| @dnd-kit/utilities | ^3.2.2 | MIT License | https://dndkit.com/ |
| @tiptap/react + Extensions | ^3.13.0 | MIT License | https://tiptap.dev/ |
| @tiptap/starter-kit | ^3.13.0 | MIT License | https://tiptap.dev/ |
| Chart.js | ^4.5.1 | MIT License | https://www.chartjs.org/ |
| react-chartjs-2 | ^5.3.1 | MIT License | https://react-chartjs-2.js.org/ |
| class-variance-authority | ^0.7.1 | Apache License 2.0 | https://cva.style/ |
| clsx | ^2.1.1 | MIT License | https://github.com/lukeed/clsx |
| Lucide React | ^0.555.0 | ISC License | https://lucide.dev/ |
| react-dropzone | ^14.3.8 | MIT License | https://react-dropzone.js.org/ |
| tailwind-merge | ^3.4.0 | MIT License | https://github.com/dcastil/tailwind-merge |
| PDF.js (pdfjs-dist) | 6.4.299 | Apache License 2.0 | https://github.com/mozilla/pdf.js |
| ↳ JBIG2-/Fax-Decoder (aus PDFium), mitgeliefert unter `assets/pdfjs-*/wasm/` | 6.4.299 | BSD 3-Clause | https://pdfium.googlesource.com/pdfium/ |
| ↳ OpenJPEG (JPEG-2000-Decoder), `assets/pdfjs-*/wasm/` | 6.4.299 | BSD 2-Clause | https://www.openjpeg.org/ |
| ↳ qcms (Farbprofile), `assets/pdfjs-*/wasm/` | 6.4.299 | MIT License | https://github.com/FirefoxGraphics/qcms |
| ↳ Farbprofil CGATS001Compat-v2-micro, `assets/pdfjs-*/iccs/` | 6.4.299 | CC0 1.0 | https://github.com/saucecontrol/Compact-ICC-Profiles |
| ↳ Foxit-Standardschriften, `assets/pdfjs-*/standard_fonts/` | 6.4.299 | BSD-artig (Foxit) | https://pdfium.googlesource.com/pdfium/ |
| ↳ Liberation-Schriften, `assets/pdfjs-*/standard_fonts/` | 6.4.299 | GPL 2.0 mit Schrift-Ausnahme (Red Hat) | https://github.com/liberationfonts/liberation-fonts |
| ↳ Adobe-CMaps, `assets/pdfjs-*/cmaps/` | 6.4.299 | BSD 3-Clause (Adobe) | https://github.com/adobe-type-tools/cmap-resources |
| Tailwind CSS | ^3.4.17 | MIT License | https://tailwindcss.com/ |
| Vite | ^7.2.4 | MIT License | https://vite.dev/ |
| TypeScript | ~5.9.3 | Apache License 2.0 | https://www.typescriptlang.org/ |
| Vitest | ^4.0.18 | MIT License | https://vitest.dev/ |
| ESLint | ^9.39.1 | MIT License | https://eslint.org/ |
| @testing-library/react | ^16.3.2 | MIT License | https://testing-library.com/ |

## React Zeiterfassung (Mobile PWA)

| Bibliothek | Version | Lizenz | Quelle |
|---|---|---|---|
| React | ^19.2.0 | MIT License | https://react.dev/ |
| React DOM | ^19.2.0 | MIT License | https://react.dev/ |
| React Router DOM | ^7.10.1 | MIT License | https://reactrouter.com/ |
| html5-qrcode | ^2.3.8 | Apache License 2.0 | https://github.com/nicbarker/html5-qrcode |
| idb | ^8.0.3 | ISC License | https://github.com/nicbarker/html5-qrcode |
| ONNX Runtime Web *(in scanic-ml gebündelt, schlanker Eigenbau)* | 1.23 | MIT License | https://github.com/microsoft/onnxruntime |
| jsPDF | ^3.0.4 | MIT License | https://github.com/parallax/jsPDF |
| Lucide React | ^0.556.0 | ISC License | https://lucide.dev/ |
| scanic | 1.6.0 | MIT License | https://github.com/marquaye/scanic |
| scanic-ml (Modell DocCornerNet LEAN + ONNX-Laufzeit) | 0.2.0 | MIT License | https://www.npmjs.com/package/scanic-ml |
| react-webcam | ^7.2.0 | MIT License | https://github.com/nicbarker/html5-qrcode |
| Tailwind CSS | ^4.1.17 | MIT License | https://tailwindcss.com/ |
| vite-plugin-pwa | ^1.2.0 | MIT License | https://vite-pwa-org.netlify.app/ |

---

## Lizenzhinweise

### Apache License 2.0
Betrifft: Spring Boot, Mustang Project, Flyway, Apache PDFBox, Apache Commons Text,
ZXing, html5-qrcode, class-variance-authority, TypeScript, PDF.js

Die PDF.js-Hilfsdateien unter `assets/pdfjs-*/` werden unverändert mitgeliefert; ihre
Lizenztexte liegen jeweils daneben (`LICENSE*`).

> Licensed under the Apache License, Version 2.0 (the "License");
> you may not use this file except in compliance with the License.
> You may obtain a copy of the License at
>
>     http://www.apache.org/licenses/LICENSE-2.0
>
> Unless required by applicable law or agreed to in writing, software distributed under
> the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF
> ANY KIND, either express or implied. See the License for the specific language governing
> permissions and limitations under the License.

### MIT License
Betrifft: Lombok, jsoup, humanizer-de (Schreibregeln der E-Mail-KI), React, React DOM, React Router, dnd-kit, Tiptap, Chart.js,
clsx, tailwind-merge, Tailwind CSS, Vite, Vitest, jsPDF, scanic, scanic-ml (inkl. Modell DocCornerNet, Architektur von mapo80/DocCornerNet-CoordClass),
ONNX Runtime Web, react-dropzone, react-webcam u.a.

> Permission is hereby granted, free of charge, to any person obtaining a copy of this
> software and associated documentation files (the "Software"), to deal in the Software
> without restriction, including without limitation the rights to use, copy, modify, merge,
> publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons
> to whom the Software is furnished to do so, subject to the following conditions:
>
> The above copyright notice and this permission notice shall be included in all copies or
> substantial portions of the Software.

### LGPL 2.1 / MPL 2.0
Betrifft: OpenPDF

OpenPDF steht unter der LGPL 2.1 und alternativ der MPL 2.0. Bei Weitergabe als Teil
dieser Software wird OpenPDF als unveränderte Bibliothek (JAR) eingebunden. Der
Quellcode von OpenPDF ist verfügbar unter: https://github.com/LibrePDF/OpenPDF

Gemäß LGPL 2.1 §6 hat der Anwender das Recht, die OpenPDF-Bibliothek durch eine eigene,
kompatible Version zu ersetzen.

### EPL 2.0 / GPL 2.0 mit Classpath Exception
Betrifft: Jakarta Mail, Jakarta Activation, H2 Database

Diese Bibliotheken stehen unter der Eclipse Public License bzw. GPL 2.0 mit
Classpath Exception, die eine Nutzung in Nicht-GPL-Projekten ohne Copyleft-Pflicht
für das Gesamtprojekt erlaubt.

- Eclipse Public License 2.0: https://www.eclipse.org/legal/epl-2.0/
- GPL 2.0 mit Classpath Exception: https://openjdk.org/legal/gplv2+ce.html

### BSD 2-Clause License
Betrifft: PostgreSQL JDBC Driver (pgJDBC)

> Redistribution and use in source and binary forms, with or without modification, are
> permitted provided that the following conditions are met:
>
> 1. Redistributions of source code must retain the above copyright notice, this list of
>    conditions and the following disclaimer.
> 2. Redistributions in binary form must reproduce the above copyright notice, this list
>    of conditions and the following disclaimer in the documentation and/or other materials
>    provided with the distribution.

- Lizenztext: https://jdbc.postgresql.org/license/

### ISC License
Betrifft: Lucide React, idb

> Permission to use, copy, modify, and/or distribute this software for any purpose with
> or without fee is hereby granted, provided that the above copyright notice and this
> permission notice appear in all copies.

### BSD 3-Clause License
Betrifft: OpenCV, Jakarta Activation (EDL 1.0)

> Redistribution and use in source and binary forms, with or without modification, are
> permitted provided that the following conditions are met:
>
> 1. Redistributions of source code must retain the above copyright notice, this list of
>    conditions and the following disclaimer.
> 2. Redistributions in binary form must reproduce the above copyright notice, this list
>    of conditions and the following disclaimer in the documentation and/or other materials
>    provided with the distribution.
> 3. Neither the name of the copyright holder nor the names of its contributors may be
>    used to endorse or promote products derived from this software without specific prior
>    written permission.

---

## Hinweis

Diese Datei dient der Erfüllung der Lizenzbedingungen aller eingebundenen Drittanbieter-
Bibliotheken. Für die vollständigen Lizenztexte wird auf die jeweiligen Quellen und die
Dateien in den Bibliotheks-Archiven (JAR/node_modules) verwiesen.

Letzte Aktualisierung: November 2026
