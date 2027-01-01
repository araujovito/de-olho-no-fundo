import Moldura from '../moldura';
import { metadados } from '../metadados.mjs';
import Simulador from './Simulador';
import { parametrosCenario } from './calculo.mjs';
import './calculadora.css';
export const metadata=metadados({titulo:'Quanto do patrimônio veio do meu bolso?',descricao:'Simulação matemática de aportes e rendimentos compostos.',caminho:'/calculadora',imagem:'sobre'});
export default async function Pagina({searchParams}){
 const {valores,aviso}=parametrosCenario(await searchParams ?? {});
 return <Moldura><section className="produto"><p className="tipo">Ferramentas · Simulação hipotética</p><h1>Quanto do patrimônio veio do meu bolso?</h1><Simulador valores={valores} aviso={aviso}/><p><a href="/">Voltar ao RURA11</a> · <a href="/como-foi-feito">Como foi feito</a></p></section></Moldura>;
}
