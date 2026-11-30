# Data Model: Market Economic Intelligence

Esta feature no crea entidades persistentes ni modifica el esquema.

## Valores de entrada

| Valor | Origen | Regla |
|---|---|---|
| Mercado | Punto de integración | Sólo `primary` o `p2p` |
| Cantidad | Resultado definitivo de compra | Entero positivo |
| Importe | Resultado definitivo de compra | `BigDecimal` positivo, créditos virtuales |

## Series de observabilidad

| Nombre lógico | Nombre Prometheus | Unidad | Etiqueta |
|---|---|---|---|
| `devchester.market.purchases` | `devchester_market_purchases_total` | compras | `market` |
| `devchester.market.tokens.traded` | `devchester_market_tokens_traded_total` | tokens | `market` |
| `devchester.market.trade.volume` | `devchester_market_trade_volume_total` | créditos virtuales | `market` |

Para cada fila hay exactamente dos series: `market="primary"` y `market="p2p"`.

## Ciclo de vida

1. Al arrancar, se registran los seis contadores con valor inicial cero.
2. Una compra nueva llega a estado confirmado con cantidad e importe definitivo.
3. El componente programa el incremento para después del commit efectivo o lo ejecuta
   sólo si no existe sincronización transaccional activa.
4. Un rollback descarta el incremento diferido.
5. Un replay, rechazo o resultado pendiente no llega al paso 3.

Los contadores se reinician al reiniciar el proceso y no se persisten.
