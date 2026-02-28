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
        - [x] Tanque completo se puede mover/rotar con gestos táctiles
        - [x] Movimiento progresivo
        - [x] "Torreta" (caballo) puede girar independientemente
    - Entrada táctil
        - [x] Rotación del modelo mediante arrastre con un dedo. 
        - [x] Zoom con gesto de pellizco (pinch).
    - Shaders:
        - [x] Shaders deberá usa al menos una textura (por ejemplo, textura de color/base).
        - [x] Iluminación por fragmento (per-pixel), como mínimo un modelo difuso tipo Lambert, calculado en el fragment shader.
        - [x] Iluminación depende de la orientación real de la superficie (normales) y de la posición/ dirección de la luz.
### Opcional
<!-- Pensar equivalent per a mi i explicar com ho implementaria en el meu codi -->
- [ ] Añadir un pequeño escenario o suelo sobre el que repose el tanque.
- [ ] Modelar el cañón como un objeto independiente dentro de la torreta.
- [ ] Implementar retroceso del cañón al disparar.
- [ ] Hacer que el tanque pueda disparar balas visibles que se muevan por la escena.
- [ ] Permitir controlar el disparo mediante un botón en pantalla o un gesto.

## Demo
Se puede ver la demo del proyecto en la carpeta de este zip como [demo_ContentProviders.mp4](demo_ContentProviders.mp4). Cualquier problema con la versión entregada por Moodle (tanto del proyecto como del README) se puede usar el repositorio donde se encuentra alojada la práctica: [https://github.com/solsolet/OpenGLES.git](https://github.com/solsolet/OpenGLES.git).
Para probar la aplicación diretamente en un dispositivo Android (SDK <= 35) se puede instalar la APK: [OpenGL-app.apk](OpenGL-app.apk) o descargándola de [GitHub](https://github.com/solsolet/OpenGLES/releases/tag/base).

## 📋 Resumen de la arquitectura
```bash
es.ua.eps.opengles/
├── MainActivity.kt        → Punto de entrada. Crea la Scene, configura el GLSurfaceView,
│                            gestiona el ciclo de vida (onResume/onPause/onDestroy)
│
├── MyGLSurfaceView.kt     → Vista OpenGL personalizada. Captura eventos táctiles:
│                            arrastre con un dedo (rotación), pinch (zoom),
│                            zonas laterales (rotación independiente del caballo)
│
├── MyRendererGL30.kt      → Renderer OpenGL ES 3.0. Gestiona el ciclo de render:
│                            onSurfaceCreated → compila shaders, inicializa GL
│                            onSurfaceChanged → adapta viewport y cámara
│                            onDrawFrame      → gameLoop, subida a GPU, draw calls
│                            Carga texturas con BitmapFactory + GLUtils
│
├── Scene.kt               → Contenedor de modelos y cámara. Expone rootModel
│                            (pilota, raíz de la jerarquía) y childModel (cavall)
│
├── Model.kt               → Datos de un objeto 3D: vértices, índices, posición,
│                            rotación, escala, textureId, parent (jerarquía).
│                            worldMatrix() multiplica la matriz local por la del padre
│
├── Camera.kt              → Cámara perspectiva. LookAt + perspectiva.
│                            updateViewport() recalcula el aspect ratio
│
└── ObjLoader.kt           → Parser de archivos .obj. Lee posiciones (v), UVs (vt),
                             normales (vn) y caras (f). Construye un VBO interleaved
                             [X,Y,Z, NX,NY,NZ, U,V] con índices desambiguados
```

## Implementació
He usado la plantilla base proporcionada por Moodle para empezar el proyecto.

### Modelado
He creado un modelo del personaje de _Hora de Aventuras_ James Baxter con Blender 5.0. El modelo contiene 2 partes independientes exportadas como ficheros `.obj` separados:
- `caballo.obj`: el caballo (equivalente a la torreta del tanque)
- `pelota.obj`: la pelota sobre la la que va montado (equivalente a la base del tanque)

La textura se ha creado com una paleta de colores plana (`gradient_palete.png`). En Blender se ha hecho _UV unwrapping_ manual: seleccionando cada cara y usando *U → Project from View*, arrastrando las caras UV hasta la zona de color deseada de la paleta.

Exportación: *File → Export → Wavefront (.obj)* con las opciones *Include UVs*, *Include Normals* y *Write Materials* activadas. Cada objecto se ha exportado per separado con *Selection Only*.

### Carga del modelo: ObjLoader
El fichero `.obj` no se puede cargar directamente como VBO porque los índices de posición, UV y normal son independientes en el formato OBJ, pero OpenGL necesita un solo índice por vértice.

El parser `ObjLoader.kt` lo resuelve construyendo un `indexMap: Map<String, Int>` donde la clave es la combinación `"v_idx/vt_idx/vn_idx"`. Cada vez que aparece una combinación nueva, se añade un nuevo vértice al VBO final con el formato interleaved `[X,Y,Z, NX,NY,NZ, U,V]` (8 floats por vértice, 32 bytes de stride). Las caras de más de 3 vértices se triangulan con fan triangulation.

### Jerarquía de transformaciones
Los dos modelos siguen una jerarquía padre-hijo:
```
pilota (raíz)
  └── cavall (hijo)
```

La clase `Model` tiene un campo `parent: Model?`. El método `worldMatrix()` calcula la matriz de transformación final multiplicando recursivamente:

```kotlin
fun worldMatrix(): FloatArray {
    val local = modelMatrix()        // T × Rx × Ry × Rz × S
    val p = parent ?: return local
    val result = FloatArray(16)
    Matrix.multiplyMM(result, 0, p.worldMatrix(), 0, local, 0)
    return result
}
```

Cuando la pelota gira, el caballo hereda la transformación automáticamente porque el renderer usa `model.worldMatrix()` en lugar de `model.modelMatrix()` para calcular la MVP.

### Iluminación Lambert (por fragmento)
La iluminación se implementa en los shaders **GLSL**. El modelo de Lambert calcula la intensidad difusa como el producto escalar entre la normal de la superficie y la dirección hacia la luz:

```glsl
diffuse = max(dot(N, L), 0.0)
```

**Vertex shader** — transforma las normales y posiciones en el *world space*:
```glsl
vNormal  = mat3(uModel) * aNormal;
vFragPos = vec3(uModel * vec4(aPosition, 1.0));
```
Se usa `mat3(uModel)` porque las normales son vectores de dirección (no puntos), y se necesita ignorar la traslación.

**Fragment shader** — calcula Lambert por cada píxel:
```glsl
vec3 N    = normalize(vNormal);
vec3 L    = normalize(uLightPos - vFragPos);
float diff = max(dot(N, L), 0.0);

vec3 texColor = texture(uTexture, vTexCoord).rgb;
vec3 ambient  = 0.2 * texColor;           // luz base para zonas con sombra
vec3 diffuse  = diff * uLightColor * texColor;

fragColor = vec4(ambient + diffuse, 1.0);
```

El resultado es que las caras orientadas hacia la luz `(5, 10, 5)` aparecen claras, y las que miran en sentido contrario aparecen oscuras pero no completamente negras gracias al término ambiente.

### Entrada táctil

La gestión del toque se implementa en `MyGLSurfaceView`, que extiende de `GLSurfaceView`.

**Rotación (un dedo):** En cada `ACTION_MOVE` se calcula el delta `(dx, dy)` respecto a la posición anterior. La pantalla se divide en tres zonas:
- Zona central (50% central): rota el conjunto (pilota + cavall) vía `rootModel.rotateDegrees(dy, dx, 0)`
- Zona izquierda (25%): gira el caballo independientemente hacia la izquierda
- Zona derecha (25%): gira el caballo independientemente hacia la derecha

**Zoom (pinch):** `ScaleGestureDetector` de Android calcula el `scaleFactor` entre frames de toque. Se aplica en `camera.eyeZ`:
```kotlin
s.camera.eyeZ /= factor          // scaleFactor>1 → acerca, <1 → aleja
s.camera.eyeZ = eyeZ.coerceIn(2f, 50f)
```
Todos los cambios de estado desde el toque se hacen vía `queueEvent { }` para garantizar que se ejecutan en el _GL thread_.

## Problemas encontrados
### `.obj` en `res/drawable` en lugar de `assets/`
Los ficheros `.obj` y la textura se pusieron inicialmente en `res/drawable/`, que solo acepta `.xml` y `.png`. Solución: moverlos a `app/src/main/assets/` y acceder vía `context.assets.open(path)`.

### Crash en el constructor: Context null
La carga del modelo (`ObjLoader.load(this, ...)`) se llamaba al constructor de la Activity (`<init>`), donde el Context aún no existe. Solución: mover la carga dentro de `onCreate()`.

### `FLOATS_PER_VERTEX` incorrecto
El modelo original usaba 6 floats por vértice (X,Y,Z,R,G,B). Al cambiar al formato con normales y UV (X,Y,Z,NX,NY,NZ,U,V = 8 floats) hace falta actualizar `FLOATS_PER_VERTEX = 8` y todos los `glVertexAttribPointer` y el stride (32 bytes).

### `textureLocation` usaba `programId` antes de asignarlo
En `buildProgram()`, la variable local se llama `program` pero se usaba `programId` (que vale 0 en ese punto). Solución: usar `program` para obtener todas las locations de uniforms.

### `MyGLSurfaceView` no se inflaba desde XML
Android necesita el constructor `(Context, AttributeSet?)` para inflar vistas desde XML. El constructor original solo tenia `(Context)`. Solución: añadir el segundo parámetro `attrs: AttributeSet? = null`.

### Pinch no detectado
El `ScaleGestureDetector` no recibía los eventos de dos dedos porque el filtro `if (event.pointerCount == 1)` se aplicaba antes de pasar el evento al detector. Solución: llamar siempre `scaleDetector.onTouchEvent(event)` como la primera instrucción de `onTouchEvent`, sin condiciones.

### UV invertidas verticalmente
Blender exporta la coordenada V de las UVs invertida respecto a OpenGL. Si la textura aparece del revés verticalmente, aplicar `1.0f - t[1]` al parser para la coordenada V.