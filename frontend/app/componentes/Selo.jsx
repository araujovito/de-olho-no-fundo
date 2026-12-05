const tipos = { neutro: '', marca: ' selo-marca', ausente: ' selo-ausente', divergencia: ' selo-divergencia' };

/**
 * Selo: sempre uma palavra ("Sim", "Não comparável", "Sem relatório aceito"), nunca só cor. "divergencia" leva
 * hachura e "ausente" borda tracejada: a diferença é de textura, não de cor de alerta.
 */
export default function Selo({ tipo = 'neutro', children }) {
  return <span className={'selo' + (tipos[tipo] ?? '')}>
    {tipo === 'divergencia' ? <span>{children}</span> : children}
  </span>;
}
