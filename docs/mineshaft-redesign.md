# Salas de minerales y conexiones de Minas — 1.2.20

## Cuatro variantes de la sala de minerales

Las cuatro plantillas tienen 17 bloques de ancho, 26 de largo y 11 de alto. Las entradas miden 3 bloques de ancho por 4 de alto.

- `minerales_4`: cuatro entradas centradas, una en cada pared.
- `minerales_3`: tres entradas en T; la entrada norte centrada y dos entradas laterales desplazadas hacia el extremo norte.
- `minerales_2`: dos entradas centradas en los extremos del eje largo.
- `minerales_1`: una entrada centrada en un extremo y tres barriles ocultos, separados por la sala detrás de bloques de Mena X Tier I.

Todas las variantes usan piedra, cobblestone, cobblestone con musgo, madera de abeto, soportes y vetas abundantes de Mena X Tier I. Al copiarse a la dungeon, la Mena X se convierte en los minerales ponderados configurados. En la variante de una entrada, minar el bloque de mena que cubre cada escondite revela el barril colocado detrás.

## Lógica de conexiones

Cada entrada detectada se asigna a una única conexión:
- un túnel a otra sala, o
- una puerta de salida de la expedición.

Por tanto, el número de conexiones de una sala coincide con su número de entradas. Las salas de una entrada pueden seleccionarse como salas terminales durante el crecimiento del mapa, en vez de reservarlas solo para la última sala.

La detección y alineación de túneles admite entradas laterales desplazadas, como las dos de la variante en T. Los pasos de sala y túnel tienen 3 bloques de paso y 4 de altura.

## Compilación

- Minecraft 1.21.1
- Fabric Loader 0.20.1
- Java toolchain 25
- Versión del mod: 1.2.20
