import { getLegacyTranslation } from '../../legacy_translations/lib'

import type { HoldingAvailability } from '../../api-helpers/holding/types'

/** Availability label, or the field name without a value. */
export function availabilityLabel(availability?: HoldingAvailability): string {
  return availability
    ? getLegacyTranslation(`cataloging.holding.availability.${availability}`)
    : getLegacyTranslation('cataloging.holding.availability')
}
