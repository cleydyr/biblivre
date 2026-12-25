# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users

- **Library staff at the desk**: librarians and assistants who catalogue materials, lend and take back holdings, and manage patrons over a full working day.
- **Volunteers and lightly trained staff**: people who run the library occasionally or without formal training in library science or MARC cataloguing. The interface has to explain itself to them.
- **Patrons and the public**: readers who search the catalogue and check their own lendings and reservations.

Library administrators (configuration, permissions, reports) also use the system but were not named as a primary audience.

## Product Purpose

Biblivre (Biblioteca Livre Internacional) is a library management system and public catalogue (OPAC). It covers cataloguing, circulation (lending, returns, reservations, fines), patron management, acquisition and reporting.

The SPA is a new React interface, marked "Experimental", that gradually replaces the classic JSP interface one module at a time. The classic interface stays available ("Voltar para a interface clássica") until migration is complete. Success means each migrated module does everything its classic counterpart did, in a form staff and patrons find easier to use.

## Positioning

- **Free and open source.** No licence cost, so it serves libraries that could not otherwise afford a management system.
- **Brazilian and Portuguese-first.** Built for Brazilian libraries and their cataloguing practice: MARC21, CDD/CDU classification, CNPq knowledge areas. Portuguese is the primary language; Spanish and English are also supported.

## Operating Context

- Libraries deploy Biblivre themselves. One installation can serve several libraries (multi-schema), and the SPA starts by asking which library to use.
- Staff sign in; patrons can search without signing in. The menu shown depends on each user's permissions.
- Cataloguing works on MARC records in four record databases: main (Principal), work (Trabalho), private (Privada) and trash (Lixeira). Records can be edited as a form or as raw MARC.
- Circulation vocabulary is defined in `CONTEXT.md` (Holding, Lending, Lend, Renew, Return, Fine, Reservation, Return slip, User). Use those terms.

## Capabilities and Constraints

- **Feature parity first.** A migrated SPA page must do everything the classic page did before the classic page can be retired.
- **Keep classic terminology.** Use the labels staff already know from the classic interface, even where a newer term exists. Field labels for cataloguing come from the existing translations.
- The SPA calls the legacy JSON endpoints and new `/api/v2` REST APIs. It is built with React, TypeScript and Elastic UI (EUI), and features are gated by Flagsmith feature flags.
- Translations: Portuguese (pt-BR) first; Spanish and English exist in the legacy translations. Some server messages arrive in the server's configured language.

## Evidence on Hand

- Default sample data and real catalogues in development databases. No testimonials, case studies or usage figures have been provided. Do not invent library counts, adoption figures or customer quotes.

## Product Principles

1. **Never lose a capability.** Migration replaces an interface, not a feature; parity is the bar for retiring a classic page.
2. **Speak the library's language.** Use the terminology staff already know and the domain vocabulary in `CONTEXT.md`; do not rename concepts for novelty.
3. **Usable without training.** A volunteer with no cataloguing background should be able to complete the common tasks; expert depth such as raw MARC stays available without getting in their way.
4. **Accessible to everyone, including the public.** Patrons and staff of all abilities must be able to use every page.
5. **Free for those who need it most.** The system exists for libraries that could not otherwise afford one; nothing should depend on paid services or put a cost in front of them.

## Accessibility & Inclusion

Required: eMAG (Modelo de Acessibilidade em Governo Eletrônico) together with WCAG. eMAG applies to the Brazilian public libraries and agencies that use the system.

- **WCAG target:** 2.2 AA. The Playwright tests check each SPA page against it with axe (`e2e/tests/accessibility.spec.ts`). axe finds only part of the possible problems, so keyboard and screen reader checks are still needed.
