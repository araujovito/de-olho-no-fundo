// Preload só do servidor Next de teste. Data.now e os timeouts continuam reais.
const dataDoCenario = '2027-01-02T12:00:00Z';
globalThis.Date = new Proxy(globalThis.Date, {
  construct(Original, argumentos, derivada) {
    return Reflect.construct(Original, argumentos.length ? argumentos : [dataDoCenario], derivada);
  },
});
