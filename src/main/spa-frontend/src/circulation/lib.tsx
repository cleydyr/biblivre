import { useMemo } from 'react'
import { useIntl } from 'react-intl'

import { BIBLIVRE_ENDPOINT } from '../api-helpers/constants'
import { getStoredSchema } from '../api-helpers/schema/storage'
import { getDateLocale } from '../i18n/locales'
import { when } from '../lib/arrays'

import { UserStatusBadge, UserTypeBadge } from './UserBadges'

import type { Moment } from 'moment'
import type { IntlShape } from 'react-intl'

import type { User } from '../api-helpers/circulation/response-types'
import type { CirculationSearchPayload } from '../api-helpers/circulation/types'
import type { BibliographicRecord } from '../api-helpers/search/response-types'
import type { EuiDescriptionListItem } from '../components/types'
import type { ISO8601Date } from '../types'

import type { CirculationSearchControlConfig } from './types'

type BiblioForDescriptionList = Pick<
  BibliographicRecord,
  'title' | 'author' | 'publication_year' | 'shelf_location'
>

export function useBiblioDescriptionListItems(
  biblio: BiblioForDescriptionList,
  shelfLocation?: string,
): EuiDescriptionListItem[] {
  const { formatMessage } = useIntl()

  const location = shelfLocation ?? biblio.shelf_location

  return [
    ...when(biblio.title).element((title) => ({
      title: formatMessage({
        defaultMessage: 'Título',
        id: 'search.bibliographic.title',
      }),
      description: title,
    })),
    ...when(biblio.author).element((author) => ({
      title: formatMessage({
        defaultMessage: 'Autor',
        id: 'search.bibliographic.author',
      }),
      description: author,
    })),
    ...when(biblio.publication_year).element((publicationYear) => ({
      title: formatMessage({
        defaultMessage: 'Ano de publicação',
        id: 'search.bibliographic.publication_year',
      }),
      description: publicationYear,
    })),
    ...when(location).element((shelfLocationValue) => ({
      title: formatMessage({
        defaultMessage: 'Localização',
        id: 'search.bibliographic.shelf_location',
      }),
      description: shelfLocationValue,
    })),
  ]
}

export function getUserPhotoUrl(photoId: string): string {
  const schema = getStoredSchema()
  const mediaPath = schema
    ? `${schema}/DigitalMediaController/?id=${encodeURIComponent(photoId)}`
    : `DigitalMediaController/?id=${encodeURIComponent(photoId)}`

  return `${BIBLIVRE_ENDPOINT}/${mediaPath}`
}

export function useUserPanelDescriptionListItems(
  user: User,
): EuiDescriptionListItem[] {
  const { formatMessage } = useIntl()

  return [
    {
      title: formatMessage({
        defaultMessage: 'Nome',
        id: 'circulation.user.flyout.name',
      }),
      description: user.name,
    },
    {
      title: formatMessage({
        defaultMessage: 'Matrícula',
        id: 'circulation.user.flyout.enrollment',
      }),
      description: user.enrollment || String(user.id),
    },
    {
      title: formatMessage({
        defaultMessage: 'Tipo',
        id: 'circulation.user.flyout.type',
      }),
      description: <UserTypeBadge type={user.type} />,
    },
    {
      title: formatMessage({
        defaultMessage: 'Situação',
        id: 'circulation.user.flyout.status',
      }),
      description: <UserStatusBadge status={user.status} />,
    },
  ].filter((item) => item.description)
}

type CirculationDateFormat = {
  formatCirculationDate: (date: string | undefined) => string
  formatCirculationDateTime: (date: string | undefined) => string
}

/** Dates in the language of the interface, or a dash when there is none. */
export function useCirculationDateFormat(): CirculationDateFormat {
  const { locale } = useIntl()

  return useMemo(() => {
    const dateLocale = getDateLocale(locale)

    const format =
      (options: Intl.DateTimeFormatOptions) => (date: string | undefined) =>
        date
          ? Intl.DateTimeFormat(dateLocale, options).format(new Date(date))
          : '-'

    return {
      formatCirculationDate: format({ dateStyle: 'short' }),
      formatCirculationDateTime: format({
        dateStyle: 'short',
        timeStyle: 'short',
      }),
    }
  }, [locale])
}

/**
 * Amounts in the library's configured currency (`general.currency`), written
 * as in the language of the interface.
 */
export function useFineAmountFormat() {
  const { formatNumber } = useIntl()

  return (value: number, currencySymbol = ''): string => {
    const amount = formatNumber(value, {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    })

    return [currencySymbol, amount].filter(Boolean).join(' ')
  }
}

export function getStandardNumbers(
  biblio: Pick<BibliographicRecord, 'isbn' | 'issn' | 'isrc'> | undefined,
  { formatMessage }: Pick<IntlShape, 'formatMessage'>,
): { label: string; value: string }[] {
  return [
    ...when(biblio?.isbn).element((value) => ({
      label: formatMessage({
        defaultMessage: 'ISBN',
        id: 'search.bibliographic.isbn',
      }),
      value,
    })),
    ...when(biblio?.issn).element((value) => ({
      label: formatMessage({
        defaultMessage: 'ISSN',
        id: 'search.bibliographic.issn',
      }),
      value,
    })),
    ...when(biblio?.isrc).element((value) => ({
      label: formatMessage({
        defaultMessage: 'ISRC',
        id: 'search.bibliographic.isrc',
      }),
      value,
    })),
  ]
}

export function toISO8601Date(date: Moment | null): ISO8601Date | '' {
  if (!date) {
    return ''
  }

  return date
    .clone()
    .startOf('day')
    .toISOString()
    .slice(0, -'.000Z'.length) as ISO8601Date
}

export function toCirculationSearchPayload(
  searchConfig: CirculationSearchControlConfig,
): CirculationSearchPayload {
  const { query, searchField, isAdvancedSearch } = searchConfig

  if (isAdvancedSearch) {
    const {
      createdAtRange,
      modifiedAtRange,
      usersWithPendingFines,
      usersWithLateLendings,
      usersWhoHaveLoginAccess,
      usersWithoutUserCard,
      inactiveUsersOnly,
    } = searchConfig.filters

    return {
      query,
      field: searchField === 'name_or_id' ? '' : searchField,
      mode: 'advanced',
      created_start: toISO8601Date(createdAtRange.from),
      created_end: toISO8601Date(createdAtRange.to),
      modified_start: toISO8601Date(modifiedAtRange.from),
      modified_end: toISO8601Date(modifiedAtRange.to),
      users_with_pending_fines: usersWithPendingFines,
      users_with_late_lendings: usersWithLateLendings,
      users_who_have_login_access: usersWhoHaveLoginAccess,
      users_without_user_card: usersWithoutUserCard,
      inactive_users_only: inactiveUsersOnly,
    }
  }

  return {
    query,
    field: searchField === 'name_or_id' ? '' : searchField,
    mode: 'simple',
  }
}
