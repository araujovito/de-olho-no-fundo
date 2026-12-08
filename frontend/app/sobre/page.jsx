// Página de case (briefing, checklist de submissão): o problema, a tese de design nas cinco frases, o método, as
// decisões, os números do projeto, o glossário (gerado de app/glossario.mjs) e os créditos. Texto informativo, sem marketing. Versão em inglês em /en/about.
import Moldura from '../moldura';
import TabelaDados from '../componentes/TabelaDados';
import { metadados, SITE } from '../metadados.mjs';
import { NUMEROS } from '../case.mjs';
import { Glossario } from '../glossario.mjs';

export const metadata = metadados({
  titulo: 'Sobre o projeto',
  descricao: 'O problema, a tese de design, o método (fontes, conciliação, look-through, testes), as decisões e os números do ' + SITE + '.',
  caminho: '/sobre', imagem: 'sobre',
});

const REPO = 'https://github.com/araujovito/de-olho-no-fundo';

export default function Sobre() {
  const secoes = [['#problema', 'Problema'], ['#tese', 'Tese'], ['#metodo', 'Método'], ['#decisoes', 'Decisões'],
    ['#numeros', 'Números'], ['#glossario', 'Glossário'], ['#creditos', 'Créditos']];
  return <Moldura pagina="sobre" secoes={secoes}>
    <div className="produto">
      <p className="tipo">Sobre o projeto · <a href="#glossario">Glossário</a> · <a href="/en/about" lang="en" hrefLang="en">English version</a></p>
      <h1>{SITE}<small>Uma ficha de Fiagro (fundo do agronegócio) em que cada número tem endereço no documento oficial</small></h1>
    </div>
    <div className="texto-case">
      <section id="problema" className="secao" aria-labelledby="t-problema">
        <div className="secao-cab"><h2 id="t-problema">O problema</h2></div>
        <p>O RURA11 é um Fiagro com mais de 110 mil cotistas e cerca de R$ 1,6 bilhão de patrimônio. Ele aplica em créditos do
          agronegócio e em cotas de outros Fiagros. Quem tem a cota quer saber quem deve ao fundo, quanto está com os
          maiores devedores e o que mudou de um trimestre para outro.</p>
        <p>A resposta existe, mas espalhada em três documentos que não conversam. O Informe Mensal, formulário que o fundo
          entrega todo mês à Comissão de Valores Mobiliários (CVM), traz só totais. A CDA, carteira declarada a cada
          trimestre em XML, traz cada título, com o emissor, mas sem o devedor. Ela fica no Fundos.NET, sistema em que os
          fundos publicam os documentos. O Relatório Gerencial, relatório mensal da gestora em PDF, traz o devedor pelo
          nome, sem o código do título. Nenhum deles traz o CNPJ do devedor final, o número de registro na Receita
          Federal, e eles nem sempre dizem a mesma coisa.</p>
      </section>

      <section id="tese" className="secao" aria-labelledby="t-tese">
        <div className="secao-cab"><h2 id="t-tese">A tese de design</h2></div>
        <ol className="lista-case">
          <li><strong>Cada número tem endereço.</strong> O site é uma ficha de fundo no formato que bancos e gestoras já
            usam. A diferença: todo valor leva à página, à linha e à data do documento oficial de onde saiu.</li>
          <li><strong>O desenho é o de um extrato conferível, não o de uma vitrine.</strong> A hierarquia vem de tamanho,
            peso e alinhamento; a cor fica para a marca e para os dados.</li>
          <li><strong>Neutralidade é decisão de design.</strong> Concentração é soma, não nota. Divergência entre
            documentos aparece como dois valores lado a lado, com a fonte de cada um, sem vermelho e sem ícone de alerta.</li>
          <li><strong>O atraso do dado é visível.</strong> A CDA é trimestral: a competência, o mês a que os números se
            referem, acompanha cada bloco. O que não foi divulgado ou não pôde ser detalhado ocupa espaço no gráfico, com
            nome e motivo.</li>
          <li><strong>Em 30 segundos, no celular.</strong> O leitor vê quem deve ao fundo, quanto do patrimônio está com os
            maiores e o que mudou desde o trimestre anterior. Vê também onde a gestora e a CDA não dizem a mesma coisa.</li>
        </ol>
        <p>A interação que resume a tese é o &quot;ver origem&quot;, em qualquer linha de devedor. Ela abre o documento, o id
          no Fundos.NET, a página, a linha e a posição no PDF. Mostra também o nó do XML da CDA, a etapa e a confiança da
          ligação, a data de coleta e o hash do arquivo. Funciona sem JavaScript (é um <code>details</code> nativo), por teclado e com leitor de tela.</p>
      </section>

      <section id="metodo" className="secao" aria-labelledby="t-metodo">
        <div className="secao-cab"><h2 id="t-metodo">O método</h2></div>
        <h3>Fontes</h3>
        <p>Informe Mensal de FII (fundo de investimento imobiliário) e de Fiagro (dados abertos da CVM, ODbL), CDA e
          Relatório Gerencial (Fundos.NET). A coleta faz uma chamada por vez e guarda cada arquivo original com SHA-256 e
          data de coleta. Reimportar não duplica nada, e documento reapresentado vira versão nova sem apagar a anterior.</p>
        <h3>Leitura com autoverificação</h3>
        <p>A tabela do Relatório Gerencial é lida pelas coordenadas das palavras no PDF. Antes de aceitar o documento, a
          soma das linhas é conferida com o total impresso, e o total com o PL (patrimônio líquido) da CDA. Se não fecha,
          o documento é recusado com o motivo, e o mês aparece como &quot;sem relatório aceito&quot;, nunca como zero.</p>
        <h3>Conciliação</h3>
        <p>A conciliação liga cada linha do relatório a uma posição da CDA, em cinco etapas: da taxa e do valor até o %PL.
          Cada etapa usa atribuição ótima, e o histórico dos trimestres anteriores desempata. Cada par guarda a etapa, a
          confiança e a evidência. O que as duas fontes não dizem igual vai para um livro de divergências, com os dois
          lados e sem escolher um.</p>
        <h3>Look-through</h3>
        <p>O look-through abre a carteira de cada fundo investido. A cota de cada Fiagro investido é aberta pela CDA dele,
          na proporção do RURA11, até três níveis e sem contar nada duas vezes. A soma das partes é conferida com o PL ao
          centavo. O que não abre fica como &quot;não detalhado&quot;, com o tamanho e o motivo. Achado: nenhum fundo investido
          publica Relatório Gerencial. Por isso, a parte indireta chega ao emissor declarado (quem a CDA aponta como
          emissor), não ao devedor.</p>
        <h3>Testes</h3>
        <p>No backend, testes de unidade, de propriedade e de integração com PostgreSQL real, e teste de mutação no CI. No
          frontend, testes das contas e da renderização dos gráficos, com respostas reais da API. Os documentos oficiais ficam
          fora do repositório e os testes que dependem deles conferem os números publicados.</p>
        <p className="legenda">Detalhes: <a href={REPO + '/blob/main/docs/conciliacao.md'}>conciliação</a>,{' '}
          <a href={REPO + '/blob/main/docs/lookthrough.md'}>look-through</a>,{' '}
          <a href={REPO + '/blob/main/docs/fontes.md'}>fontes e limites</a>,{' '}
          <a href={REPO + '/blob/main/docs/design/briefing.md'}>briefing de design</a>,{' '}
          <a href={REPO + '/blob/main/docs/design/sistema.md'}>design system</a>.</p>
      </section>

      <section id="decisoes" className="secao" aria-labelledby="t-decisoes">
        <div className="secao-cab"><h2 id="t-decisoes">Decisões</h2></div>
        <dl className="ficha ficha-1">
          <div><dt>Sem preço de bolsa</dt><dd>A licença da B3 não permite publicar a cotação. O site mostra só a cota
            patrimonial, o patrimônio dividido pelo número de cotas. Ela leva sempre o rótulo &quot;não é preço de
            bolsa&quot;; o site não calcula ágio, deságio nem retorno.</dd></div>
          <div><dt>Sem nota de risco</dt><dd>Concentração é a soma dos maiores valores. Inadimplência e provisão (valor que o
            fundo separa porque pode não receber tudo) aparecem como a gestora as declarou. O site não dá nota, semáforo
            nem estrela.</dd></div>
          <div><dt>Sem vermelho</dt><dd>Divergência é dado: a palavra &quot;divergência&quot;, uma textura e os dois valores com a
            fonte de cada um. A cor fica para a marca e para as séries.</dd></div>
          <div><dt>Securitizadora não é devedora</dt><dd>A securitizadora é a empresa que emite o título. O emissor
            declarado na CDA aparece como emissor. Devedor só é
            ligado a um título com evidência, e a etapa e a confiança da ligação ficam visíveis.</dd></div>
          <div><dt>Ausente não é zero</dt><dd>Mês sem relatório aceito quebra a linha; parcela que não pôde ser aberta
            ocupa espaço no gráfico, com o motivo.</dd></div>
          <div><dt>Posição restrita não aparece</dt><dd>Posições com prazo de confidencialidade na CDA ficam agregadas,
            sem emissor, código ou quantidade.</dd></div>
          <div><dt>Sem JavaScript para os gráficos</dt><dd>Os gráficos são SVG gerados no servidor, com tabela
            equivalente e texto alternativo; nada se move sozinho na página.</dd></div>
        </dl>
      </section>

      <section id="numeros" className="secao" aria-labelledby="t-numeros">
        <div className="secao-cab"><h2 id="t-numeros">Números do projeto</h2>
          <span className="data-base">Importação de 05/12/2026</span></div>
        <TabelaDados rotulo="Tabela dos números do projeto, com o detalhe de cada um">
          <thead><tr><th scope="col">Item</th><th scope="col" className="numero">Número</th><th scope="col">Detalhe</th></tr></thead>
          <tbody>{NUMEROS.map(n => <tr key={n.pt}><th scope="row">{n.pt}</th><td className="numero">{n.valor}</td>
            <td>{n.detalhePt}</td></tr>)}</tbody>
        </TabelaDados>
      </section>

      <section id="glossario" className="secao" aria-labelledby="t-glossario">
        <div className="secao-cab"><h2 id="t-glossario">Glossário</h2></div>
        <p>As siglas e os termos do site, em ordem alfabética, cada um com âncora própria. Cada página também explica o
          termo na primeira vez em que ele aparece.</p>
        <Glossario />
      </section>

      <section id="creditos" className="secao" aria-labelledby="t-creditos">
        <div className="secao-cab"><h2 id="t-creditos">Créditos</h2></div>
        <dl className="ficha ficha-1">
          <div><dt>Projeto e desenvolvimento</dt><dd>Vitor Barbosa Araujo (<a href={REPO}>código no GitHub</a>)</dd></div>
          <div><dt>Dados</dt><dd>CVM (Portal de Dados Abertos, <a href="https://opendatacommons.org/licenses/odbl/1-0/">ODbL 1.0</a>);
            documentos do Fundos.NET, que são do administrador e da gestora e não são redistribuídos.</dd></div>
          <div><dt>Tipografia</dt><dd>IBM Plex Sans e IBM Plex Mono, <a href="/fonts/IBM-Plex-OFL.txt">SIL Open Font License 1.1</a>.</dd></div>
          <div><dt>Pilha</dt><dd>Java 21, Spring Boot, PostgreSQL, Flyway, Apache PDFBox; Next.js e React com componentes de
            servidor; Docker Compose; GitHub Actions.</dd></div>
          <div><dt>Aviso</dt><dd>Projeto independente, sem vínculo com o administrador, a gestora, a CVM ou a B3. Não é
            recomendação de investimento.</dd></div>
        </dl>
      </section>
    </div>
  </Moldura>;
}
