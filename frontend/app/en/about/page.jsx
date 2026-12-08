// Case page in English for international juries; same content as /sobre. The site itself is in Portuguese.
import Moldura from '../../moldura';
import TabelaDados from '../../componentes/TabelaDados';
import { metadados, SITE } from '../../metadados.mjs';
import { NUMEROS, valorEn } from '../../case.mjs';

export const metadata = metadados({
  titulo: 'About the project',
  descricao: 'The problem, the design thesis, the method (sources, reconciliation, look-through, tests), the decisions and the figures behind ' + SITE + '.',
  caminho: '/en/about', imagem: 'sobre', idioma: 'en',
});

const REPO = 'https://github.com/araujovito/de-olho-no-fundo';

export default function About() {
  const secoes = [['#problem', 'Problem'], ['#thesis', 'Thesis'], ['#method', 'Method'], ['#decisions', 'Decisions'],
    ['#figures', 'Figures'], ['#credits', 'Credits']];
  return <Moldura pagina="sobre" secoes={secoes} idioma="en">
    <div className="produto">
      <p className="tipo">About the project · <a href="/sobre" lang="pt-BR" hrefLang="pt-BR">Versão em português</a></p>
      <h1>{SITE}<small>A Brazilian agribusiness fund fact sheet where every number has an address in the official document</small></h1>
    </div>
    <div className="texto-case">
      <section id="problem" className="secao" aria-labelledby="t-problem">
        <div className="secao-cab"><h2 id="t-problem">The problem</h2></div>
        <p>RURA11 is a Fiagro (a listed Brazilian agribusiness credit fund) with over 110,000 unit holders and about
          BRL 1.6 billion in net assets. It invests in agribusiness receivables and in units of other Fiagros. Unit holders
          want to know who owes the fund, how much sits with the largest obligors and what changed from one quarter to
          the next.</p>
        <p>The answer exists, but it is spread over three documents that do not talk to each other. The monthly report
          filed with the CVM, Brazil&apos;s securities regulator, has totals only. The quarterly portfolio filing (CDA), in
          XML on Fundos.NET, has each security and its issuer, but not the obligor. The monthly manager&apos;s report, in
          PDF, has the obligor by name, without the security code. None of them carries the final obligor&apos;s tax id,
          and they do not always agree.</p>
      </section>

      <section id="thesis" className="secao" aria-labelledby="t-thesis">
        <div className="secao-cab"><h2 id="t-thesis">The design thesis</h2></div>
        <ol className="lista-case">
          <li><strong>Every number has an address.</strong> The site is a fund fact sheet in the format banks and asset
            managers already use. The difference: every value leads to the page, line and date of the official document
            it came from.</li>
          <li><strong>It is designed as a statement you can audit, not a showcase.</strong> Hierarchy comes from size,
            weight and alignment; colour is reserved for the brand and for data.</li>
          <li><strong>Neutrality is a design decision.</strong> Concentration is a sum, not a score. A discrepancy between
            documents is shown as two values side by side, each with its source, with no red and no warning icon.</li>
          <li><strong>Data lag is visible.</strong> The CDA is quarterly: the reference month travels with every block.
            What was not disclosed or could not be broken down takes up space in the chart, with a name and a reason.</li>
          <li><strong>In 30 seconds, on a phone.</strong> The reader sees who owes the fund, how much of the net assets
            sits with the largest obligors and what changed since the previous quarter. The reader also sees where the
            manager and the CDA disagree.</li>
        </ol>
        <p>The interaction that sums up the thesis is &quot;ver origem&quot; (see source), on any obligor row. It opens the
          document, its Fundos.NET id, page, line and position in the PDF. It also shows the CDA XML node, the matching
          step and confidence, the collection date and the file hash. It works without JavaScript (a native <code>details</code> element), by
          keyboard and with screen readers.</p>
      </section>

      <section id="method" className="secao" aria-labelledby="t-method">
        <div className="secao-cab"><h2 id="t-method">Method</h2></div>
        <h3>Sources</h3>
        <p>Monthly FII and Fiagro reports (CVM open data, ODbL), CDA and manager&apos;s report (Fundos.NET). Collection
          makes one request at a time and stores each original file with its SHA-256 and collection date. Re-importing
          never duplicates, and a restated document becomes a new version without deleting the previous one.</p>
        <h3>Reading with self-checks</h3>
        <p>The manager&apos;s report table is read from word coordinates in the PDF. Before a document is accepted, the sum
          of its lines is checked against the printed total, and the total against the CDA net assets. If they do not
          match, the document is rejected with the reason, and the month shows as &quot;no accepted report&quot;, never as zero.</p>
        <h3>Reconciliation</h3>
        <p>Each report line is matched to a CDA position in five steps, from rate and value down to % of net assets. Each
          step uses optimal assignment, and previous quarters break ties. Each pair keeps its step,
          confidence and evidence. Whatever the two sources state differently goes into a discrepancy log, with both
          sides and without picking one.</p>
        <h3>Look-through</h3>
        <p>Each investee Fiagro is opened through its own CDA, in RURA11&apos;s proportion, up to three levels deep and
          without double counting. The parts are checked against net assets to the cent. Whatever cannot be opened stays
          as &quot;not broken down&quot;, with its size and reason. Finding: no investee fund publishes a manager&apos;s report,
          so the indirect part reaches the declared issuer, not the obligor.</p>
        <h3>Tests</h3>
        <p>In the backend, unit, property-based and PostgreSQL integration tests, plus mutation testing in CI. In the
          frontend, tests of the chart arithmetic and rendering, using real API responses. Official documents stay outside the
          repository, and the tests that use them check the published figures.</p>
        <p className="legenda">Details (in Portuguese): <a href={REPO + '/blob/main/docs/conciliacao.md'}>reconciliation</a>,{' '}
          <a href={REPO + '/blob/main/docs/lookthrough.md'}>look-through</a>,{' '}
          <a href={REPO + '/blob/main/docs/fontes.md'}>sources and limits</a>,{' '}
          <a href={REPO + '/blob/main/docs/design/briefing.md'}>design brief</a>,{' '}
          <a href={REPO + '/blob/main/docs/design/sistema.md'}>design system</a>.</p>
      </section>

      <section id="decisions" className="secao" aria-labelledby="t-decisions">
        <div className="secao-cab"><h2 id="t-decisions">Decisions</h2></div>
        <dl className="ficha ficha-1">
          <div><dt>No exchange price</dt><dd>The exchange (B3) licence does not allow publishing quotes. The site shows only
            net asset value per unit, always labelled &quot;not the exchange price&quot;, and computes no premium, discount or return.</dd></div>
          <div><dt>No risk score</dt><dd>Concentration is the sum of the largest values; defaults and provisions appear as
            the manager declared them. No grade, traffic light or star.</dd></div>
          <div><dt>No red</dt><dd>A discrepancy is data: the word &quot;divergência&quot;, a texture and both values with their
            sources. Colour is for the brand and the series.</dd></div>
          <div><dt>A securitiser is not an obligor</dt><dd>The issuer declared in the CDA is shown as issuer. An obligor is
            linked to a security only with evidence, and the step and confidence of the link are visible.</dd></div>
          <div><dt>Missing is not zero</dt><dd>A month without an accepted report breaks the line; a part that could not be
            opened takes up space in the chart, with its reason.</dd></div>
          <div><dt>Restricted positions are not shown</dt><dd>Positions under a confidentiality period in the CDA are
            aggregated, without issuer, code or quantity.</dd></div>
          <div><dt>No JavaScript for charts</dt><dd>Charts are SVG rendered on the server, with an equivalent table and a
            text alternative; nothing on the page moves by itself.</dd></div>
        </dl>
      </section>

      <section id="figures" className="secao" aria-labelledby="t-figures">
        <div className="secao-cab"><h2 id="t-figures">Project figures</h2>
          <span className="data-base">Import of 5 December 2026</span></div>
        <TabelaDados rotulo="Table of project figures, with the detail of each">
          <thead><tr><th scope="col">Item</th><th scope="col" className="numero">Figure</th><th scope="col">Detail</th></tr></thead>
          <tbody>{NUMEROS.map(n => <tr key={n.en}><th scope="row">{n.en}</th><td className="numero">{valorEn(n.valor)}</td>
            <td>{n.detalheEn}</td></tr>)}</tbody>
        </TabelaDados>
      </section>

      <section id="credits" className="secao" aria-labelledby="t-credits">
        <div className="secao-cab"><h2 id="t-credits">Credits</h2></div>
        <dl className="ficha ficha-1">
          <div><dt>Design and development</dt><dd>Vitor Barbosa Araujo (<a href={REPO}>source code on GitHub</a>)</dd></div>
          <div><dt>Data</dt><dd>CVM (Open Data Portal, <a href="https://opendatacommons.org/licenses/odbl/1-0/">ODbL 1.0</a>);
            Fundos.NET documents, which belong to the administrator and the manager and are not redistributed.</dd></div>
          <div><dt>Typeface</dt><dd>IBM Plex Sans and IBM Plex Mono, <a href="/fonts/IBM-Plex-OFL.txt">SIL Open Font License 1.1</a>.</dd></div>
          <div><dt>Stack</dt><dd>Java 21, Spring Boot, PostgreSQL, Flyway, Apache PDFBox; Next.js and React server
            components; Docker Compose; GitHub Actions.</dd></div>
          <div><dt>Disclaimer</dt><dd>Independent project, not affiliated with the administrator, the manager, the CVM or
            B3. Not investment advice.</dd></div>
        </dl>
      </section>
    </div>
  </Moldura>;
}
