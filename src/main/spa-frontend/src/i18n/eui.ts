// Text for EUI's built-in labels, most of them read only by screen readers.
// Without it assistive technology announces English text ("All actions, row 1")
// on a Portuguese page, which eMAG does not allow.
export const ptBREuiLabels = {
  'euiBasicTable.deselectRows': 'Desmarcar linhas',
  'euiBasicTable.noItemsMessage': 'Nenhum item encontrado',
  'euiBasicTable.selectAllRows': 'Selecionar todas as linhas',
  'euiBasicTable.selectThisRow': 'Selecionar linha {index}',
  'euiBasicTable.tablePagination': 'Paginação da tabela: {tableCaption}',
  'euiCallOut.dismissAriaLabel': 'Dispensar este aviso',
  'euiCollapsedItemActions.allActions': 'Todas as ações, linha {index}',
  'euiCollapsedItemActions.allActionsDisabled':
    'As ações de cada item ficam desativadas enquanto houver linhas selecionadas.',
  'euiCollapsedItemActions.allActionsTooltip': 'Todas as ações',
  'euiFlyoutCloseButton.ariaLabel': 'Fechar esta janela',
  'euiFormControlLayoutClearButton.label': 'Limpar campo',
  'euiGlobalToastList.clearAllToastsButtonAriaLabel':
    'Limpar todas as notificações',
  'euiGlobalToastList.clearAllToastsButtonDisplayText': 'Limpar tudo',
  'euiModal.closeModal': 'Fecha esta janela',
  'euiPagination.page': 'Página',
  'euiPagination.of': 'de',
  'euiPaginationButtonArrow.firstPage': 'Primeira página',
  'euiPaginationButtonArrow.lastPage': 'Última página',
  'euiPaginationButtonArrow.nextPage': 'Próxima página',
  'euiPaginationButtonArrow.previousPage': 'Página anterior',
  'euiTableSortMobile.sorting': 'Ordenação',
  'euiToast.dismissToast': 'Dispensar notificação',
  'euiToast.newNotification': 'Uma nova notificação foi exibida',
  'euiBasicTable.caption.emptyState': '(vazia)',
  'euiBasicTable.caption.itemCountPart.withTotalItemCount':
    'Exibindo {itemCount} de {totalItemCount} linhas de dados.',
  'euiBasicTable.caption.paginationPart.withPageCount':
    'Página {page} de {pageCount}.',
  'euiBasicTable.caption.tableName': 'Tabela de dados',
  'euiCodeBlock.label': 'Bloco de código {language}:',
  'euiCodeBlockCopy.copy': 'Copiar',
  'euiExternalLinkIcon.externalTarget.screenReaderOnlyText': '(externo)',
  'euiExternalLinkIcon.newTarget.screenReaderOnlyText':
    '(externo, abre em uma nova aba ou janela)',
  'euiFieldPassword.maskPassword': 'Ocultar senha',
  'euiFieldPassword.showPassword':
    'Mostrar a senha como texto. Atenção: a senha ficará visível na tela.',
  'euiFieldSearch.clearSearchButtonLabel': 'Limpar pesquisa',
  'euiFilePicker.filesSelected': '{fileCount} arquivos selecionados',
  'euiFilePicker.promptText': 'Selecione ou arraste e solte um arquivo',
  'euiFilePicker.removeSelected': 'Remover',
  'euiFilePicker.removeSelectedAriaLabel': 'Remover arquivos selecionados',
  'euiFlyout.screenReaderFocusTrapShards':
    'Você ainda pode navegar com Tab por outras regiões da página.',
  'euiFlyout.screenReaderModalDialog':
    'Você está em uma janela modal. Pressione Escape ou clique fora da janela para fechar.',
  'euiFlyout.screenReaderNoOverlayMaskDialog':
    'Você está em uma janela modal. Para fechar, pressione Escape.',
  'euiForm.addressFormErrors': 'Corrija os erros destacados.',
  'euiFormControlLayoutDelimited.delimiterLabel': 'até',
  'euiLoadingStrings.ariaLabel': 'Carregando',
  'euiModal.screenReaderModalDialog':
    'Você está em uma janela modal. Pressione Escape ou clique fora da janela para fechar.',
  'euiPagination.collection': 'coleção',
  'euiPagination.firstRangeAriaLabel': 'Pulando as páginas 2 a {lastPage}',
  'euiPagination.fromEndLabel': 'a partir do fim',
  'euiPagination.last': 'Última',
  'euiPagination.lastRangeAriaLabel':
    'Pulando as páginas {firstPage} a {lastPage}',
  'euiPagination.pageOfTotalCompressed': '{page} de {total}',
  'euiPaginationButton.longPageString': 'Página {page} de {totalPages}',
  'euiPaginationButton.shortPageString': 'Página {page}',
  'euiPopover.screenReaderAnnouncement':
    'Você está em uma janela. Pressione Escape ou clique fora dela para fechar.',
  'euiSideNav.mobileToggleAriaLabel': 'Abrir ou fechar a navegação',
  'euiSkeletonLoading.loadedAriaText': '{contentAriaLabel}: carregado',
  'euiSkeletonLoading.loadingAriaText': 'Carregando {contentAriaLabel}',
  'euiStat.loadingText': 'Carregando o valor',
  'euiTableHeaderCell.titleTextWithDesc': '{innerText}; {description}',
  'euiTablePagination.allRows': 'Exibindo todas as linhas',
  'euiTablePagination.rowsPerPage': 'Linhas por página',
  'euiTablePagination.rowsPerPageOption': '{rowsPerPage} linhas',
  'euiTablePagination.rowsPerPageOptionShowAllRows': 'Exibir todas as linhas',
}

type EuiLabels = Record<keyof typeof ptBREuiLabels, string>

export const esEuiLabels: EuiLabels = {
  'euiBasicTable.deselectRows': 'Deseleccionar filas',
  'euiBasicTable.noItemsMessage': 'No se encontró ningún elemento',
  'euiBasicTable.selectAllRows': 'Seleccionar todas las filas',
  'euiBasicTable.selectThisRow': 'Seleccionar fila {index}',
  'euiBasicTable.tablePagination': 'Paginación de la tabla: {tableCaption}',
  'euiCallOut.dismissAriaLabel': 'Descartar este aviso',
  'euiCollapsedItemActions.allActions': 'Todas las acciones, fila {index}',
  'euiCollapsedItemActions.allActionsDisabled':
    'Las acciones de cada elemento se desactivan mientras haya filas seleccionadas.',
  'euiCollapsedItemActions.allActionsTooltip': 'Todas las acciones',
  'euiFlyoutCloseButton.ariaLabel': 'Cerrar esta ventana',
  'euiFormControlLayoutClearButton.label': 'Limpiar campo',
  'euiGlobalToastList.clearAllToastsButtonAriaLabel':
    'Limpiar todas las notificaciones',
  'euiGlobalToastList.clearAllToastsButtonDisplayText': 'Limpiar todo',
  'euiModal.closeModal': 'Cierra esta ventana',
  'euiPagination.page': 'Página',
  'euiPagination.of': 'de',
  'euiPaginationButtonArrow.firstPage': 'Primera página',
  'euiPaginationButtonArrow.lastPage': 'Última página',
  'euiPaginationButtonArrow.nextPage': 'Página siguiente',
  'euiPaginationButtonArrow.previousPage': 'Página anterior',
  'euiTableSortMobile.sorting': 'Orden',
  'euiToast.dismissToast': 'Descartar notificación',
  'euiToast.newNotification': 'Ha aparecido una nueva notificación',
  'euiBasicTable.caption.emptyState': '(vacía)',
  'euiBasicTable.caption.itemCountPart.withTotalItemCount':
    'Mostrando {itemCount} de {totalItemCount} filas de datos.',
  'euiBasicTable.caption.paginationPart.withPageCount':
    'Página {page} de {pageCount}.',
  'euiBasicTable.caption.tableName': 'Tabla de datos',
  'euiCodeBlock.label': 'Bloque de código {language}:',
  'euiCodeBlockCopy.copy': 'Copiar',
  'euiExternalLinkIcon.externalTarget.screenReaderOnlyText': '(externo)',
  'euiExternalLinkIcon.newTarget.screenReaderOnlyText':
    '(externo, se abre en una nueva pestaña o ventana)',
  'euiFieldPassword.maskPassword': 'Ocultar contraseña',
  'euiFieldPassword.showPassword':
    'Mostrar la contraseña como texto. Atención: la contraseña quedará visible en la pantalla.',
  'euiFieldSearch.clearSearchButtonLabel': 'Limpiar búsqueda',
  'euiFilePicker.filesSelected': '{fileCount} archivos seleccionados',
  'euiFilePicker.promptText': 'Seleccione o arrastre y suelte un archivo',
  'euiFilePicker.removeSelected': 'Quitar',
  'euiFilePicker.removeSelectedAriaLabel': 'Quitar los archivos seleccionados',
  'euiFlyout.screenReaderFocusTrapShards':
    'Aún puede recorrer con Tab otras regiones de la página.',
  'euiFlyout.screenReaderModalDialog':
    'Está en una ventana modal. Presione Escape o haga clic fuera de la ventana para cerrarla.',
  'euiFlyout.screenReaderNoOverlayMaskDialog':
    'Está en una ventana modal. Para cerrarla, presione Escape.',
  'euiForm.addressFormErrors': 'Corrija los errores resaltados.',
  'euiFormControlLayoutDelimited.delimiterLabel': 'hasta',
  'euiLoadingStrings.ariaLabel': 'Cargando',
  'euiModal.screenReaderModalDialog':
    'Está en una ventana modal. Presione Escape o haga clic fuera de la ventana para cerrarla.',
  'euiPagination.collection': 'colección',
  'euiPagination.firstRangeAriaLabel': 'Se omiten las páginas 2 a {lastPage}',
  'euiPagination.fromEndLabel': 'desde el final',
  'euiPagination.last': 'Última',
  'euiPagination.lastRangeAriaLabel':
    'Se omiten las páginas {firstPage} a {lastPage}',
  'euiPagination.pageOfTotalCompressed': '{page} de {total}',
  'euiPaginationButton.longPageString': 'Página {page} de {totalPages}',
  'euiPaginationButton.shortPageString': 'Página {page}',
  'euiPopover.screenReaderAnnouncement':
    'Está en una ventana. Presione Escape o haga clic fuera de ella para cerrarla.',
  'euiSideNav.mobileToggleAriaLabel': 'Abrir o cerrar la navegación',
  'euiSkeletonLoading.loadedAriaText': '{contentAriaLabel}: cargado',
  'euiSkeletonLoading.loadingAriaText': 'Cargando {contentAriaLabel}',
  'euiStat.loadingText': 'Cargando el valor',
  'euiTableHeaderCell.titleTextWithDesc': '{innerText}; {description}',
  'euiTablePagination.allRows': 'Mostrando todas las filas',
  'euiTablePagination.rowsPerPage': 'Filas por página',
  'euiTablePagination.rowsPerPageOption': '{rowsPerPage} filas',
  'euiTablePagination.rowsPerPageOptionShowAllRows': 'Mostrar todas las filas',
}

// EUI's own text is already in English.
export const enUSEuiLabels = {}
