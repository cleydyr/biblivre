import {
  EuiButton,
  EuiButtonEmpty,
  EuiModal,
  EuiModalBody,
  EuiModalFooter,
  EuiModalHeader,
  EuiModalHeaderTitle,
  EuiRadioGroup,
  EuiSpacer,
  useGeneratedHtmlId,
} from '@elastic/eui'
import { useState } from 'react'
import { FormattedMessage } from 'react-intl'

import LibraryHeading from './components/LibraryHeading'

import type { FC } from 'react'

import type { SchemaListItem } from './api-helpers/types'

type Props = {
  schemas: SchemaListItem[]
  initialSchemaId: string | null
  onClose: () => void
  onConfirm: (schemaId: string) => void
}

function resolveSelectedSchemaId(
  initialSchemaId: string | null,
  schemas: SchemaListItem[],
): string {
  if (initialSchemaId !== null) {
    return initialSchemaId
  }

  return schemas[0]?.schema ?? ''
}

// Render only while open: the selection is initialised on mount, so each
// opening starts from the active schema.
const SchemaSelectionModal: FC<Props> = ({
  schemas,
  initialSchemaId,
  onClose,
  onConfirm,
}) => {
  const [selectedId, setSelectedId] = useState(() =>
    resolveSelectedSchemaId(initialSchemaId, schemas),
  )
  const modalTitleId = useGeneratedHtmlId()

  return (
    <EuiModal aria-labelledby={modalTitleId} onClose={onClose}>
      <EuiModalHeader>
        <EuiModalHeaderTitle id={modalTitleId}>
          <FormattedMessage
            defaultMessage='Selecionar biblioteca'
            id='app.schema.modal.title'
          />
        </EuiModalHeaderTitle>
      </EuiModalHeader>
      <EuiModalBody>
        <EuiRadioGroup
          compressed
          idSelected={selectedId}
          name='biblivre-schema'
          options={schemas.map((s) => ({
            id: s.schema,
            label: (
              <LibraryHeading
                name={`${s.name} (${s.schema})`}
                subtitle={s.subtitle}
                subtitleMaxWidth='100%'
                titleSize='s'
              />
            ),
            value: s.schema,
          }))}
          onChange={(id) => setSelectedId(id)}
        />
        <EuiSpacer size='m' />
      </EuiModalBody>
      <EuiModalFooter>
        <EuiButtonEmpty onClick={onClose}>
          <FormattedMessage
            defaultMessage='Cancelar'
            id='app.schema.modal.cancel'
          />
        </EuiButtonEmpty>
        <EuiButton
          fill
          disabled={!selectedId}
          onClick={() => onConfirm(selectedId)}
        >
          <FormattedMessage
            defaultMessage='Confirmar'
            id='app.schema.modal.confirm'
          />
        </EuiButton>
      </EuiModalFooter>
    </EuiModal>
  )
}

export default SchemaSelectionModal
