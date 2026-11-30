# Contract: Market Economic Metrics

## Exposición

Las métricas se publican únicamente mediante el endpoint administrativo existente
`/actuator/prometheus`; esta feature no crea endpoints ni modifica seguridad.

## Familias de métricas

```text
devchester_market_purchases_total{market="primary|p2p"}
devchester_market_tokens_traded_total{market="primary|p2p"}
devchester_market_trade_volume_total{market="primary|p2p"}
```

Todas son contadores acumulativos del proceso. `trade_volume` se expresa en créditos
virtuales y se usa para análisis agregado, no contabilidad financiera.

## Reglas de etiquetas

- Etiqueta permitida: `market`.
- Valores permitidos: `primary`, `p2p`.
- No se permiten etiquetas de usuario, jugador, oferta, transacción, cotización,
  idempotencia, balance, importe individual, URL, payload ni credenciales.

## Semántica

- `purchases`: incrementa en uno por compra nueva comprometida.
- `tokens_traded`: incrementa por la cantidad definitiva comprometida.
- `trade_volume`: incrementa por el importe definitivo comprometido.
- Rechazos, rollbacks, pendientes y replays no cambian los valores.
