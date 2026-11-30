# Demostracion de Grafana por PowerShell

`grafana-demo.ps1` reproduce de forma interactiva el flujo de la coleccion
Postman `Devchester United - Grafana Demo`, sin requerir que se copien JWT,
identificadores, cotizaciones ni claves de idempotencia.

## Ejecutar

Desde la raiz del proyecto y con Docker ya levantado:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\grafana-demo.ps1
```

En PowerShell 7 tambien puede usarse:

```powershell
pwsh -File .\scripts\grafana-demo.ps1
```

No se necesita un entorno Postman ni variables previas. La URL predeterminada de la
API es `http://localhost:18080`. El parametro opcional `-BaseUrl` solo sirve si esa
URL cambia.

El script no imprime contrasenas, JWT ni respuestas JSON completas. Ante una respuesta
ambigua, de transporte o de negocio, se detiene y **no reintenta una compra**.

## Etapas de la demostracion

1. **Preparacion**: comprueba la API, registra y autentica comprador y vendedor
   sinteticos, verifica sus creditos, selecciona un jugador operable y ejecuta la
   compra auxiliar de dos tokens del vendedor. Esta compra es necesaria para que pueda
   publicar una oferta P2P. Tras esperar 30 segundos, obtiene los seis contadores desde
   `/actuator/prometheus` usando `collector-probe` dentro de Docker y fija la linea base.
2. **Compra primaria**: recupera una cotizacion nueva, confirma un token del comprador,
   valida el resultado de negocio y los deltas primary. La serie P2P debe permanecer sin
   cambios. Espera 30 segundos y pausa para la explicacion visual.
3. **Compra P2P**: publica la oferta del vendedor, obtiene su cotizacion oficial desde
   el libro y confirma un token del comprador. Valida los deltas P2P y que primary no
   cambie desde la etapa anterior; espera otros 30 segundos.
4. **Resumen**: presenta los seis contadores con valores iniciales, finales, incremento
   esperado, incremento observado y resultado PASS/FAIL.

Las dos pausas interactivas usan `Read-Host`; solo se debe pulsar ENTER cuando se quiera
seguir con la demostracion.

## Incrementos esperados desde la linea base

La compra auxiliar se realiza antes de la linea base y no se contabiliza en esta tabla.
Los importes se toman de las respuestas confirmadas, no de un valor supuesto.

| Compra mostrada | Compras | Tokens | Volumen |
|---|---:|---:|---:|
| Primaria | `primary +1` | `primary +1` | `primary +importe confirmado` creditos virtuales |
| P2P | `p2p +1` | `p2p +1` | `p2p +importe confirmado` creditos virtuales |
| Total | `primary +1`, `p2p +1` | `primary +1`, `p2p +1` | suma de ambos importes por mercado |

La publicacion de una oferta no incrementa contadores. Los creditos virtuales no
representan moneda real.

## Grafana y tiempos de espera

El dashboard esta disponible en `http://127.0.0.1:3000`. Prometheus recolecta cada
15 segundos; por eso el script espera 30 segundos despues de la preparacion, de la
compra primaria y de la compra P2P. Los contadores leidos por Actuator permiten comprobar
el incremento inmediatamente sin depender de la visualizacion.

Los paneles del dashboard usan `increase` y `rate`. Esas funciones consideran reinicios
de contadores, pero pueden extrapolar en los extremos del intervalo de consulta. El rango
temporal seleccionado determina que compras aparecen. Para explicar solo las dos compras
de demostracion, elija un inicio posterior a la compra auxiliar cuando la precision del
selector temporal lo permita, y un final posterior a ambas compras. Tomar la linea base
no elimina la compra auxiliar del intervalo historico de Grafana.

## Repetir otro dia

Ejecute de nuevo el mismo comando. Cada ejecucion genera nombres de usuario, correos,
contrasena en memoria y claves de idempotencia con un sufijo nuevo. No reutiliza ofertas,
cotizaciones, JWT ni identificadores de una ejecucion anterior. Se conservan los datos
historicos y los contadores existentes: el script siempre toma una nueva linea base, sin
suponer que los contadores empiezan en cero.

## Requisitos y limites

- Deben estar disponibles Docker Compose, el servicio `collector-probe`, el backend y
  el stack de observabilidad ya iniciado.
- El script ejecuta `docker compose -f backend/docker/observability-compose.yml exec -T
  collector-probe ...` para alcanzar Actuator por la red privada. No publica puertos de
  administracion ni modifica Compose, Grafana, Prometheus ni la base de datos.
- Debe existir al menos un jugador operable, con cotizacion vigente, tres tokens
  disponibles y precio compatible con los creditos iniciales. Si no existe, el script se
  detiene y lo informa; no inventa inventario ni modifica datos directamente.
- No ejecute dos instancias del script al mismo tiempo: aunque los usuarios y claves son
  distintos, ambas podrian competir por el inventario del catalogo.
