'use client';
// Reforço opcional da seleção para o comparador. O formulário funciona sem isto (GET comum; o comparador trata sobra
// e falta). Com JavaScript, a linha diz quantos fundos estão marcados, o botão só vale com dois ou mais e, no limite,
// as caixas ainda livres ficam indisponíveis, com o motivo escrito.
import { useEffect, useState } from 'react';

export default function SelecaoComparar({ formulario, maximo, minimo = 2 }) {
  const [marcados, setMarcados] = useState(null); // null: sem JavaScript (ou antes dele), nada é bloqueado
  useEffect(() => {
    const form = document.getElementById(formulario);
    if (!form) return undefined;
    const caixas = () => [...form.querySelectorAll('input[type="checkbox"][name="fundos"]')];
    const contar = () => {
      const n = caixas().filter(c => c.checked).length;
      for (const c of caixas()) c.disabled = !c.checked && n >= maximo;
      setMarcados(n);
    };
    contar();
    form.addEventListener('change', contar);
    // voltar pelo histórico devolve a página com as caixas como estavam
    window.addEventListener('pageshow', contar);
    return () => {
      form.removeEventListener('change', contar);
      window.removeEventListener('pageshow', contar);
      for (const c of caixas()) c.disabled = false;
    };
  }, [formulario, maximo]);

  const texto = marcados === null ? `Marque de ${minimo} a ${maximo} fundos na lista.`
    : marcados >= maximo ? `${marcados} de ${maximo} marcados: o comparador mostra até ${maximo} fundos por vez.`
    : marcados < minimo ? `${marcados} de ${maximo} marcados: marque ao menos ${minimo} fundos.`
    : `${marcados} de ${maximo} marcados.`;
  return <div className="comparar-barra">
    <p className="comparar-estado" role="status">{texto}</p>
    <button type="submit" className="botao" disabled={marcados !== null && marcados < minimo}>Comparar selecionados</button>
  </div>;
}
