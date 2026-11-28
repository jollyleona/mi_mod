# Criaturas especiales

El sistema actual implementa variantes especiales de criaturas hostiles vanilla. Las variantes se asignan al cargar una criatura nueva, únicamente si su ID está desbloqueado en la progresión acumulativa del mundo.

## IDs de desbloqueo

- `stalker`: Acechador. Zombis, zombis momificados y ahogados; velocidad aumentada.
- `armored`: Blindado. Zombis, zombis momificados y esqueletos; mucha más vida, resistencia al retroceso y algo más de daño.
- `infected`: Infectado. Zombis, ahogados y arañas de cueva; aplica veneno a jugadores cercanos.
- `frenzied`: Frenético. Zombis, esqueletos y arañas; hace más daño y corre más rápido, y acelera al bajar del 50% de vida.

## Desbloqueos por defecto

- Inquietud (día 10): `stalker`
- Peligro (día 25): `armored`, `infected`
- Pesadilla (día 40): `frenzied`

Los IDs se acumulan en niveles posteriores. Se pueden editar desde la pestaña **Criaturas** de la GUI (tecla O) o en `config/mi_mod/levels.json`, dentro de `unlockedCreatures`.

## Personalización

`config/mi_mod/special_creatures.json` contiene el catálogo. Cada variante define `id`, `displayName`, `baseEntities`, `weight` (probabilidad relativa; la suma de pesos elegibles actúa como probabilidad máxima de aparición), multiplicadores, resistencia al retroceso, efectos y `ability`. Las habilidades integradas disponibles son `none`, `infected_aura` y `low_health_rage`.

Después de editar archivos usa `/dificultad recargar`. Las variantes existentes conservan su identidad y vuelven a aplicar sus atributos configurados. Las criaturas que ya existían antes de desbloquear una variante no se transforman retroactivamente; las nuevas apariciones sí pueden recibirla.

## Alcance de esta fase

Esta fase cubre variantes de criaturas vanilla. Las criaturas completamente nuevas con entidad, modelo, textura, animación y renderer propios quedan para la siguiente fase; el catálogo de configuración sirve como base, pero no finge registrarlas como entidades nuevas.
