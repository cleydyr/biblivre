import { EuiText } from '@elastic/eui'
import { FormattedMessage } from 'react-intl'

import type { FC } from 'react'

/** The help the classic pages show above the search. */
const ReservationInstructions: FC<{ audience: 'staff' | 'self' }> = ({
  audience,
}) => (
  <EuiText size='s'>
    {audience === 'staff' ? (
      <p>
        <FormattedMessage
          defaultMessage='Selecione o leitor e, em seguida, o registro que será reservado. Para cancelar uma reserva, selecione o leitor que a possui. A duração da reserva depende do tipo de usuário do leitor.'
          id='circulation.reservation.instructions.staff'
        />
      </p>
    ) : (
      <p>
        <FormattedMessage
          defaultMessage='Pesquise o registro que você quer e escolha “Reservar”. Suas reservas ativas ficam nesta página, onde você também pode cancelá-las.'
          id='circulation.reservation.instructions.self'
        />
      </p>
    )}
  </EuiText>
)

export default ReservationInstructions
