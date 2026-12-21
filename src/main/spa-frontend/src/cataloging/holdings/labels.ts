import type { HoldingAvailability } from '../../api-helpers/holding/types'
import type { Holding } from '../../api-helpers/search/response-types'
import type { LegacyTranslator } from '../../legacy_translations/lib'

/** Availability label, or the field name without a value. */
export function availabilityLabel(
  translator: LegacyTranslator,
  availability?: HoldingAvailability,
): string {
  return availability
    ? translator.getLegacyTranslation(
        `cataloging.holding.availability.${availability}`,
      )
    : translator.getLegacyTranslation('cataloging.holding.availability')
}

const CALL_NUMBER_SUBFIELDS = ['a', 'b', 'c', 'd'] as const

/**
 * The holding's call number from its 090 (classification, author code,
 * volume, copy), e.g. "869.3 A474d v.1 ex.1". The list action leaves
 * `shelf_location` out, so it is read from the holding itself.
 */
export function holdingLocation(holding: Holding): string {
  const callNumber = holding.json['090']?.[0]

  if (!callNumber) {
    return [holding.shelf_location, holding.location_d]
      .filter((part) => part && part.trim() !== '')
      .join(' ')
  }

  return CALL_NUMBER_SUBFIELDS.flatMap((code) => callNumber[code] ?? [])
    .filter((part) => part.trim() !== '')
    .join(' ')
}
