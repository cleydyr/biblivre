import type { LibraryTranslations } from '../generated-sources'

/**
 * Messages of this app that show the same thing as a label of the classic
 * interface under another key. A library that renamed the label there gets the
 * same name here. Messages whose id is itself a classic key need no entry.
 */
export const LIBRARY_LABEL_KEYS: Partial<Record<string, string>> = {
  'app.header.logout': 'label.logout',
  'app.login.field.password': 'label.password',
  'app.login.field.username': 'label.username',
  'app.reports.header.title': 'menu.administration_custom_reports',
  'app.sideNav.administration': 'menu.administration',
  'app.sideNav.administration.custom_reports':
    'menu.administration_custom_reports',
  'app.sideNav.cataloging': 'menu.cataloging',
  'app.sideNav.cataloging.bibliographic': 'menu.cataloging_bibliographic',
  'app.sideNav.circulation': 'menu.circulation',
  'app.sideNav.circulation.reservation': 'menu.circulation_reservation',
  'app.sideNav.circulation.user': 'menu.circulation_user',
  'app.sideNav.circulation.user_reservation':
    'menu.circulation_user_reservation',
  'app.sideNav.search': 'menu.search',
  'app.sideNav.search.bibliographic': 'menu.search_bibliographic',
  'bibliographic-record.flyout.holdings': 'cataloging.tabs.holdings',
  'bibliographic-record.holdings-tab.accession_number':
    'search.holding.accession_number',
  'bibliographic-record.holdings-tab.available':
    'cataloging.holding.availability.available',
  'bibliographic-record.holdings-tab.holdings_availability':
    'cataloging.holding.availability',
  'bibliographic-record.holdings-tab.shelf_location':
    'search.holding.shelf_location',
  'bibliographic-record.holdings-tab.unavailable':
    'cataloging.holding.availability.unavailable',
  'cataloging.bibliographic.actions.holdings': 'cataloging.tabs.holdings',
  'cataloging.bibliographic.header': 'menu.cataloging_bibliographic',
  'cataloging.editor.tab.holdings': 'cataloging.tabs.holdings',
  'cataloging.holdings.column.accession_number':
    'search.holding.accession_number',
  'circulation.header.1': 'menu.circulation',
  'circulation.lending.page.status.available':
    'cataloging.holding.availability.available',
  'circulation.reservation.blocked.no_reader':
    'circulation.reservation.error.select_reader_first',
  'circulation.reservation.page.header': 'menu.circulation_reservation',
  'circulation.reservation.reader.enrollment': 'circulation.user_field.id',
  'circulation.reservation.reader.name': 'circulation.user_field.name',
  'circulation.reservation.reader.search_label':
    'circulation.reservation.users.title',
  'circulation.reservation.reader.status': 'circulation.user_field.status',
  'circulation.reservation.reader.type': 'circulation.user_field.short_type',
  'circulation.reservation.record.reserved_only':
    'circulation.reservation.record_list_reserved',
  'circulation.reservation.record.title':
    'circulation.reservation.holdings.title',
  'circulation.reservation.toast.cancel_failed':
    'circulation.reservation.delete_failure',
  'circulation.reservation.toast.cancelled':
    'circulation.reservation.delete_success',
  'circulation.reservation.toast.reserve_failed':
    'circulation.reservation.reserve_failure',
  'circulation.reservation.toast.reserved':
    'circulation.reservation.reserve_success',
  'circulation.user.flyout.enrollment': 'circulation.user_field.id',
  'circulation.user.flyout.name': 'circulation.user_field.name',
  'circulation.user.flyout.status': 'circulation.user_field.status',
  'circulation.user.flyout.type': 'circulation.user_field.short_type',
  'circulation.user_reservation.page.header':
    'menu.circulation_user_reservation',
  'circulation.users.table.status.active': 'circulation.user_status.active',
  'circulation.users.table.status.blocked': 'circulation.user_status.blocked',
  'circulation.users.table.status.inactive': 'circulation.user_status.inactive',
  'circulation.users.table.status.pending_issues':
    'circulation.user_status.pending_issues',
  'material-type.all': 'marc.material_type.all',
  'material-type.articles': 'marc.material_type.articles',
  'material-type.book': 'marc.material_type.book',
  'material-type.computer_legible': 'marc.material_type.computer_legible',
  'material-type.manuscript': 'marc.material_type.manuscript',
  'material-type.map': 'marc.material_type.map',
  'material-type.movie': 'marc.material_type.movie',
  'material-type.music': 'marc.material_type.music',
  'material-type.nonmusical_sound': 'marc.material_type.nonmusical_sound',
  'material-type.object_3d': 'marc.material_type.object_3d',
  'material-type.pamphlet': 'marc.material_type.pamphlet',
  'material-type.periodic': 'marc.material_type.periodic',
  'material-type.photo': 'marc.material_type.photo',
  'material-type.score': 'marc.material_type.score',
  'material-type.thesis': 'marc.material_type.thesis',
  'search.bibliographic.header.1': 'menu.search_bibliographic',
  'search.bibliographic.header.2.simple': 'menu.search_bibliographic',
}

/** Same id as a classic label, but the library's wording does not fit here. */
const EXCLUDED_IDS = new Set([
  // Their accessible names must contain the text on the button (WCAG 2.5.3).
  'circulation.reservation.button.delete',
  'circulation.reservation.button.reserve',
  // Copies that can be lent here, every copy there.
  'search.bibliographic.holdings_count',
])

/** A message already parsed, so that braces in a label are shown as typed. */
type LiteralMessage = [{ type: 0; value: string }]

export type Messages = Record<string, string | LiteralMessage>

/**
 * Puts the library's own wording over the app's messages. Only labels the
 * library has rewritten count: the classic default texts are worded for another
 * interface.
 */
export function applyLibraryLabels(
  messages: Record<string, string>,
  { labels, customized }: Pick<LibraryTranslations, 'labels' | 'customized'>,
): Messages {
  const customizedKeys = new Set(customized)

  return Object.fromEntries(
    Object.entries(messages).map(([id, message]) => {
      const key = LIBRARY_LABEL_KEYS[id] ?? id

      // A label is plain text: it cannot stand in for a message with values.
      const isReplaceable =
        customizedKeys.has(key) &&
        !EXCLUDED_IDS.has(id) &&
        !message.includes('{')

      return [
        id,
        isReplaceable
          ? ([{ type: 0, value: labels[key] }] satisfies LiteralMessage)
          : message,
      ]
    }),
  )
}
