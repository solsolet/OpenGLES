# OpenGL Es app

## Checklist
- Modelo Blender
    - [x] Modelo base
    - [x] Textura
    - [x] Exportar modelo
- App
    - [x] Carga modelo aplicación
    - [x] App lee y carga modelo desde archivo
    - [x] Cada parte del modelo deberá poder representarse como una malla independiente
    - Movimiento y jerarquía transformaciones
        - [ ] Tanque completo se puede mover/rotar con gestos táctiles
        - [ ] Movimiento progresivo
        - [ ] "Torreta" (caballo) puede girar independientemente
    - Entrada táctil
        - [ ] Rotación del modelo mediante arrastre con un dedo. 
        - [ ] Zoom con gesto de pellizco (pinch).
    - Shaders:
        - [ ] Shaders deberá usa al menos una textura (por ejemplo, textura de color/base).
        - [x] Iluminación por fragmento (per-pixel), como mínimo un modelo difuso tipo Lambert, calculado en el fragment shader.
        - [ ] Iluminación depende de la orientación real de la superficie (normales) y de la posición/ dirección de la luz.
### Opcional
<!-- Pensar equivalent per a mi -->
- [ ] Añadir un pequeño escenario o suelo sobre el que repose el tanque.
- [ ] Modelar el cañón como un objeto independiente dentro de la torreta.
- [ ] Implementar retroceso del cañón al disparar.
- [ ] Hacer que el tanque pueda disparar balas visibles que se muevan por la escena.
- [ ] Permitir controlar el disparo mediante un botón en pantalla o un gesto.



## Demo
<!-- FIXME: posar links bé -->
Se puede ver la demo del proyecto en la carpeta de este zip como demo_ContentProviders.mp4. Cualquier problema con la versión entregada por Moodle (tanto del proyecto como del README) se puede usar el repositorio donde se encuentra alojada la práctica: text

## 📋 Resumen de la arquitectura
<!-- TODO: fer-ho tipus esquema ASCII -->

## Implementació
### Modelado
He creado un modelo del personaje de Hora de Aventuras James Baxter con Blender.
### Iluminación
Lambert

### Código
He usado la plantilla vase proporcionada por Moodle para empezar el proyecto.

## Problemas encontrados