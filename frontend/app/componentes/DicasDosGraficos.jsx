'use client';

// Liga a camada de dica dos gráficos (valor no hover e no foco de teclado) uma vez, no layout. Os gráficos são
// componentes de servidor e não mandam JS; tudo o que a dica mostra já está nos data-atributos do SVG. Não renderiza
// nada: a caixa é criada por graficos/dicas.mjs, fora da árvore do React.
import { useEffect } from 'react';
import { ligarDicas } from '../graficos/dicas.mjs';

export default function DicasDosGraficos() {
  useEffect(() => ligarDicas(document), []);
  return null;
}
