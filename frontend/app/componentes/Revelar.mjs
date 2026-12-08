'use client';

// Abre e fecha um painel (menu do site, "Mais", "Nesta página" no celular). Melhoria progressiva:
// - Sem JavaScript (o HTML do servidor e o primeiro render do navegador): <details>/<summary>, que abre e fecha com
//   clique, Enter e Espaço e que o leitor de tela anuncia como recolhido/expandido.
// - Com JavaScript (depois da hidratação): <button aria-expanded aria-controls> e o painel com `hidden`; Escape fecha
//   e devolve o foco ao botão; clicar num link do painel fecha. Painel flutuante (menu, "Mais") também fecha com clique
//   fora ou quando o foco sai dele; o painel que empurra o conteúdo ("Nesta página") não fecha sozinho, para a página
//   não pular enquanto a pessoa lê.
// Escrito com createElement (sem JSX) para o teste renderizar a versão sem JavaScript no Node (navegacao.test.mjs).
import { createElement as h, useEffect, useRef, useState } from 'react';

/**
 * rotulo: conteúdo do botão (texto e ícone decorativo); id: id do painel (aria-controls); className: classe do
 * invólucro (o mesmo nas duas versões, para o CSS não mudar na hidratação); flutuante: fecha com clique ou foco fora;
 * marcado: o painel contém a página atual (data-atual, para o botão ganhar o mesmo sublinhado do item atual).
 */
export default function Revelar({ rotulo, id, className, flutuante = false, marcado = false, children }) {
  const [comJs, setComJs] = useState(false);
  const [aberto, setAberto] = useState(false);
  const raiz = useRef(null);
  const botao = useRef(null);
  useEffect(() => setComJs(true), []);
  useEffect(() => {
    if (!aberto) return undefined;
    const tecla = e => {
      if (e.key !== 'Escape') return;
      setAberto(false);
      botao.current?.focus();
    };
    const fora = e => { if (raiz.current && !raiz.current.contains(e.target)) setAberto(false); };
    document.addEventListener('keydown', tecla);
    if (flutuante) {
      document.addEventListener('pointerdown', fora);
      document.addEventListener('focusin', fora);
    }
    return () => {
      document.removeEventListener('keydown', tecla);
      document.removeEventListener('pointerdown', fora);
      document.removeEventListener('focusin', fora);
    };
  }, [aberto, flutuante]);

  const comum = { className: 'revelar ' + (className ?? ''), 'data-atual': marcado ? '' : undefined };
  if (!comJs) return h('details', comum,
    h('summary', { className: 'revelar-botao' }, rotulo),
    h('div', { id, className: 'revelar-painel' }, children));
  return h('div', { ...comum, ref: raiz, 'data-aberto': aberto ? '' : undefined },
    h('button', { type: 'button', ref: botao, className: 'revelar-botao', 'aria-expanded': aberto, 'aria-controls': id,
      onClick: () => setAberto(a => !a) }, rotulo),
    h('div', { id, className: 'revelar-painel', hidden: !aberto,
      onClick: e => { if (e.target instanceof Element && e.target.closest('a')) setAberto(false); } }, children));
}
