import type { ParametrizedLegacyEndpointPayload } from '../types'

import type { ACTIONS, CATALOGING_BIBLIOGRAPHIC_MODULE } from './constants'

type Module = typeof CATALOGING_BIBLIOGRAPHIC_MODULE

type CatalogingSavePayload = ParametrizedLegacyEndpointPayload<
  Module,
  typeof ACTIONS.SAVE,
  'id' | 'from' | 'data' | 'material_type' | 'database'
>

type CatalogingConvertPayload = ParametrizedLegacyEndpointPayload<
  Module,
  typeof ACTIONS.CONVERT,
  'id' | 'from' | 'data' | 'material_type' | 'database'
>

type CatalogingValidatePayload = ParametrizedLegacyEndpointPayload<
  Module,
  typeof ACTIONS.VALIDATE,
  'data'
>

type CatalogingDeletePayload = ParametrizedLegacyEndpointPayload<
  Module,
  typeof ACTIONS.DELETE,
  'id' | 'database'
>

type CatalogingMoveRecordsPayload = ParametrizedLegacyEndpointPayload<
  Module,
  typeof ACTIONS.MOVE_RECORDS,
  'id_list' | 'database'
>

type CatalogingItemCountPayload = ParametrizedLegacyEndpointPayload<
  Module,
  typeof ACTIONS.ITEM_COUNT,
  'database'
>

declare module '../../registry' {
  interface ParametrizedLegacyEndpointPayloadRegistry {
    CatalogingSavePayload: CatalogingSavePayload
    CatalogingConvertPayload: CatalogingConvertPayload
    CatalogingValidatePayload: CatalogingValidatePayload
    CatalogingDeletePayload: CatalogingDeletePayload
    CatalogingMoveRecordsPayload: CatalogingMoveRecordsPayload
    CatalogingItemCountPayload: CatalogingItemCountPayload
  }
}
