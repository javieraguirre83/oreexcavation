# OreExcavation para Minecraft 26.2 (Forge)

Port de **OreExcavation** (de Funwayguy y Darkosto) a **Minecraft Java 26.2 con Forge**.

Mina vetas completas de mineral y tala árboles enteros de un golpe. También puedes minar con **formas** (túneles de 3x3, escaleras, etc.).

## ⬇️ Descargar

**[Descargar el mod (.jar)](https://github.com/javieraguirre83/oreexcavation/releases/download/ultima/OreExcavation-1.14.2-forge-26.2.jar)**

1. Descarga el archivo `.jar`.
2. Presiona **Windows + R**, escribe `%appdata%\.minecraft\mods` y dale Enter.
3. Pega ahí el `.jar` y abre Minecraft con el perfil de **Forge 26.2**.

---

## ⛏️ Cómo se usa

1. Ten la herramienta correcta en la mano (pico para minerales, hacha para troncos, etc.).
2. **Mantén presionada la tecla `R`** (Excavar) mientras rompes un bloque.
3. Se rompen también todos los bloques iguales que estén pegados (la veta o el árbol completo).

Si sueltas la tecla, la excavación se detiene ("Must Hold Key").

> En la configuración puedes cambiar el modo de activación: **KEY** (tecla R), **SNEAK** (agachado), **ALWAYS** (siempre) o **DISABLED** (apagado).

---

## ⌨️ Teclas

| Tecla | Qué hace |
|---|---|
| **R** | Excavar (mantener presionada al romper) |
| **G** | Excavar sin forma: igual que la R, pero siempre como `NONE` (toda la veta), aunque tengas una forma seleccionada. Tu forma no cambia. |
| **V** | Cambiar de forma (o mantener V y usar la rueda del ratón) |
| **B** | Abrir el editor de formas (también **Ctrl + V**) |

Puedes cambiarlas en **Opciones → Controles → Asignación de teclas → OreExcavation**.

---

## 🔷 Formas

Con **V** eliges una forma: `NONE` (veta normal), `1x2`, `3x3`, `5x5`, `Stairs Up` y `Stairs Down`. Con una forma activa, al excavar se rompe esa figura hacia donde miras, y verás un **contorno blanco** sobre el bloque.

> **Tip:** con una forma seleccionada, usa la **G** para sacar una veta completa o **cosechar** sin tener que volver a `NONE`.

### Editor de formas (tecla B)
- **< >**: cambiar entre formas · **+**: nueva forma · **-**: borrar forma.
- **Clic izquierdo** en la cuadrícula: agregar/quitar un bloque de la figura.
- **Clic derecho** en la cuadrícula: mover la mira (el punto donde empieza).
- Los números de la derecha: **profundidad**, **reversa**, **escalón** y **elevación** (para escaleras).
- 🔗 **Compartir**: copia un código de tu forma, o pega un código para cargar una forma.
- ⚙️ **Engrane**: abre la configuración.

---

## 🌾 Cosechar con la R

Al usar la **R** (o la **G**) con plantas, OreExcavation las cuida para que sigan dando:

| Planta | Qué hace con la R |
|---|---|
| **Trigo, zanahoria, papa, betabel, verruga del Nether, cacao** | Cosecha todos los **maduros** conectados y los **vuelve a plantar** con la semilla que soltaron (no gasta de tu inventario). |
| **Planta de antorcha y planta de jarra** | Igual, pero como no sueltan su semilla, se replantan con semillas de **tu inventario**. Si no traes, el espacio queda vacío. |
| **Caña de azúcar, cactus, bambú, algas, enredaderas lloronas y retorcidas, hoja goteo grande** | Se lleva la planta pero **siempre deja la base** para que vuelva a crecer. |
| **Melón y calabaza** | Solo excava los **frutos**; los **tallos nunca se rompen**. |
| **Bayas dulces y bayas luminosas** | **Recoge las bayas maduras** y deja la planta. |
| **Árboles** | Donde estaba el tronco de abajo planta un **brote del mismo tipo de tu inventario**. Si no traes, no planta nada. |
| **Hongos gigantes, hongos del Nether y planta de coro** | Igual que los árboles: champiñón, hongo o flor de coro de tu inventario. |

Con la **R presionada nunca se rompen** los cultivos que no están maduros (ni los brotes), los arbustos o lianas sin bayas, ni los tallos de melón y calabaza, aunque dejes el clic presionado.

**Árboles grandes (2x2):**
- **Roble oscuro y roble pálido**: solo se replantan si traes **4 brotes**.
- **Abeto y jungla gigantes**: 4 brotes si traes 4; si no, 1.
- El **árbol de azalea** se replanta con **brote de roble** (sus troncos son de roble). El **mangle** con **propágulo**.

Sin la R, todo se rompe como en el Minecraft normal (y los árboles los corta Falling Tree). La tierra de cultivo no se toca.

Cada cosa tiene su botón **Sí/No** en la configuración (vienen prendidos): **Replantar cultivos**, **Dejar base de plantas altas**, **Proteger tallos de melón y calabaza**, **Recoger bayas sin romper la planta** y **Replantar árboles, hongos y coro**.

---

## ⚙️ Configuración

Desde el menú principal: **Mods → OreExcavation → Config**, o con el engrane del editor de formas.

- **Del jugador**: modo de activación, mostrar contorno, mantener tecla, usar el lado del bloque golpeado.
- **Del mundo** (solo en un jugador): bloques por tick, límite de bloques, alcance, historial de deshacer, hambre y experiencia por bloque, mano vacía, recoger automático, tipos de herramienta, formas, protección de TPS, listas negras y las opciones de cosecha.
- **Reload JSON Files** / **Open Config Folder**: archivos avanzados en `config/oreexcavation/` (`block_groups.json`, `tool_overrides.json`, `shapes.json`).

---

## ↩️ Deshacer

`/undo_excavation` regresa los bloques de tu última excavación. Para hacerlo debes devolver los objetos y la experiencia que obtuviste (en creativo no hace falta).
