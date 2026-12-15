import type { ParametrizedLegacyEndpointPayload } from '../types'

import type { CATALOGING_HOLDING_MODULE, HOLDING_ACTIONS } from './constants'

type Module = typeof CATALOGING_HOLDING_MODULE

type HoldingListPayload = ParametrizedLegacyEndpointPayload<
  Module,
  typeof HOLDING_ACTIONS.LIST,
  'record_id'
>

type HoldingRecordFields =
  | 'id'
  | 'record_id'
  | 'from'
  | 'data'
  | 'availability'
  | 'material_type'
  | 'database'

type HoldingSavePayload = ParametrizedLegacyEndpointPayload<
  Module,
  typeof HOLDING_ACTIONS.SAVE,
  HoldingRecordFields
>

type HoldingConvertPayload = ParametrizedLegacyEndpointPayload<
  Module,
  typeof HOLDING_ACTIONS.CONVERT,
  HoldingRecordFields
>

type HoldingDeletePayload = ParametrizedLegacyEndpointPayload<
  Module,
  typeof HOLDING_ACTIONS.DELETE,
  'id'
>

type HoldingCreateAutomaticPayload = ParametrizedLegacyEndpointPayload<
  Module,
  typeof HOLDING_ACTIONS.CREATE_AUTOMATIC,
  | 'record_id'
  | 'database'
  | 'holding_count'
  | 'holding_library'
  | 'holding_acquisition_type'
  | 'holding_acquisition_date',
  'holding_volume_number' | 'holding_volume_count'
>

declare module '../../registry' {
  interface ParametrizedLegacyEndpointPayloadRegistry {
    HoldingListPayload: HoldingListPayload
    HoldingSavePayload: HoldingSavePayload
    HoldingConvertPayload: HoldingConvertPayload
    HoldingDeletePayload: HoldingDeletePayload
    HoldingCreateAutomaticPayload: HoldingCreateAutomaticPayload
  }
}
