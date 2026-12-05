/**
 * Aviso neutro: borda esquerda na cor da marca, fundo claro; nunca amarelo, vermelho ou ícone de alerta.
 * Estados de vazio, erro da API e "sem dado divulgado" usam este componente. `bloco` quando há lista ou parágrafos.
 */
export default function Aviso({ titulo, children, bloco = false, role }) {
  const Tag = bloco ? 'div' : 'p';
  return <Tag className="aviso" role={role}>{titulo && <><strong>{titulo}</strong>{' '}</>}{children}</Tag>;
}
