'use client';

// Botão de marcar um item na "Minha lista" (Fase 9). Estado em aria-pressed; o texto visível não muda (só o sinal ao
// lado), para o nome acessível continuar o mesmo. Nada sai do navegador: lê e grava só o localStorage.
import { useEffect, useState } from 'react';
import { alternarItem, carregarLista, estaNaLista } from '../minha-lista.mjs';

function armazenamento() {
  try { return window.localStorage; } catch { return null; }
}

export default function BotaoLista({ item }) {
  const [marcado, setMarcado] = useState(false);
  const [aviso, setAviso] = useState('');
  useEffect(() => {
    const ler = () => setMarcado(estaNaLista(carregarLista(armazenamento()), item));
    ler();
    // outra aba mudou a lista
    window.addEventListener('storage', ler);
    return () => window.removeEventListener('storage', ler);
  }, [item.tipo, item.cnpj]);

  function alternar() {
    const r = alternarItem(armazenamento(), item);
    setMarcado(estaNaLista(r.itens, item));
    setAviso(r.guardado ? (r.marcado ? item.rotulo + ' entrou na sua lista, guardada só neste navegador.'
      : item.rotulo + ' saiu da sua lista.') : 'O navegador não deixou guardar a lista.');
  }

  return <span className="marcar-lista">
    <button type="button" className="botao-lista" aria-pressed={marcado} onClick={alternar}
      aria-describedby={'lista-' + item.cnpj}>
      <span aria-hidden="true" className="sinal">{marcado ? '✓' : '+'}</span> {item.rotulo} na minha lista
    </button>
    <span id={'lista-' + item.cnpj} className="so-leitor">Guardada só neste navegador; não é enviada ao servidor.</span>
    <span className="so-leitor" aria-live="polite">{aviso}</span>
  </span>;
}
