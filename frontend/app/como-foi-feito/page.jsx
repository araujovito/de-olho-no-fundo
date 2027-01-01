import Moldura from '../moldura';
import { configuracao } from '../participar/piloto.mjs';
export const dynamic = 'force-dynamic';
import { metadados } from '../metadados.mjs';
export const metadata=metadados({titulo:'Como foi feito',descricao:'Arquitetura, teste e limites do Carteira Aberta.',caminho:'/como-foi-feito',imagem:'sobre'});
export default function Pagina(){return <Moldura><article className="produto texto-case">
 <p className="tipo">Engenharia · Projeto independente</p><h1>Como foi feito o Carteira Aberta</h1>
 <p>O problema: o emissor de um título pode não ser a empresa que deve. Um investidor precisa distinguir os papéis antes de somar exposições.</p>
 <h2>Do documento à tela</h2><p>O projeto usa Java 21, Spring Boot, PostgreSQL e Flyway. O Next.js apresenta as informações. As fontes oficiais da Comissão de Valores Mobiliários (CVM) e Fundos.NET são conferidas e guardadas por versão e competência.</p>
 <h2>Decisões e alternativas</h2><p>Não fundimos linhas por nomes parecidos nem tratamos ausência de dados como zero. A conciliação preserva a divergência entre fontes; a alternativa de preencher lacunas produziria um quadro aparentemente completo e possivelmente incorreto.</p>
 <h2>Primeira calculadora</h2><p>Simulação local no navegador, sem enviar valores pessoais. A taxa anual efetiva é convertida em taxa mensal; o aporte ocorre após a remuneração de cada mês. O modelo testa extremos e compara com uma simulação mensal independente.</p>
 <h2>Teste e operação</h2><p>As branches candidatas devem passar pelos testes de unidade, acessibilidade e integração antes da publicação. A configuração histórica usa CloudFront. Não há promessa de que esta calculadora, a expansão dos fundos ou o cadastro estejam no ar. O cadastro fica desligado por padrão; só um ambiente explicitamente habilitado pode receber pedidos.</p>
 <p><a href="https://github.com/araujovito/de-olho-no-fundo/actions">Execuções de testes no GitHub</a> · <a href="/sobre">Método e limites documentais</a></p>
 <p><a href="/">Ficha RURA11</a> · <a href="/devedor/copagri">Exemplo: dossiê de Copagri</a> · <a href="/calculadora">Abrir calculadora</a></p>
 {configuracao() && <p><a href="/testar">Participar do piloto opcional</a></p>}
 </article></Moldura>}
