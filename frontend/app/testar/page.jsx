import { notFound } from 'next/navigation';
import { configuracao } from '../participar/piloto.mjs';
import FormularioPiloto from './FormularioPiloto';
export const dynamic = 'force-dynamic';
export const metadata = {title:'Piloto opcional | Carteira Aberta',robots:{index:false,follow:false}};
export default function Pagina() {
  if (!configuracao()) notFound();
  return <main id="conteudo" style={{maxWidth:640,margin:'auto',padding:'1.25rem'}}>
    <a href="/">Voltar ao Carteira Aberta</a>
    <h1>Participar do piloto</h1>
    <FormularioPiloto />
  </main>;
}
