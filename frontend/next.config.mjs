// O CSS do site (um arquivo, ~24 KB sem compressão, ~6 KB gzip) vai embutido no HTML: sem isso, a primeira pintura
// no celular espera uma ida e volta a mais, e o Lighthouse marca o arquivo como bloqueante
// (docs/design/qualidade-visual.md).
import { CABECALHOS_PUBLICOS } from './cabecalhos-seguranca.mjs';

/** @type {import('next').NextConfig} */
export default {
  experimental: { inlineCss: true },
  poweredByHeader: false,
  async headers() {
    return [{ source: '/:path*', headers: CABECALHOS_PUBLICOS }];
  },
};
