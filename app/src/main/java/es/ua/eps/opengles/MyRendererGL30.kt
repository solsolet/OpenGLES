package es.ua.eps.opengles

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import android.content.Context
import android.graphics.BitmapFactory
import android.opengl.GLUtils

class MyRendererGL30(
    private val scene: Scene,
    private val context: Context    // necessari per obrir assets (textures)
) : GLSurfaceView.Renderer {

    private var programId = 0
    private var mvpLocation = 0
    private var textureLocation = 0
    private var glReady = false
    private var lastFrameNanos: Long = 0
    private val mvpMatrix = FloatArray(16)

    private var modelLocation = 0      // uniform uModel al vertex shader
    private var lightPosLocation = 0   // uniform uLightPos al fragment shader
    private var lightColorLocation = 0 // uniform uLightColor al fragment shader

    override fun onSurfaceCreated(glUnused: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0f, 0f, 0f, 1f) // fons gris fosc
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)                   // z-buffer: no dibuixa el que queda darrere
        GLES30.glEnable(GLES30.GL_CULL_FACE)                    // descarta cares posteriors (optimització)
        GLES30.glCullFace(GLES30.GL_BACK)

        programId = buildProgram()
        // Resetegem els handles GL per si la surface es recrea (rotació de pantalla, etc.)
        scene.getModels().forEach { it.resetHandles() }
        glReady = true
        lastFrameNanos = System.nanoTime()
    }

    override fun onSurfaceChanged(glUnused: GL10?, width: Int, height: Int) {
        // Adaptem el viewport a la mida real de la pantalla
        GLES30.glViewport(0, 0, width, height)
        // La càmera necessita l'aspect ratio per no distorsionar la projecció
        scene.camera.updateViewport(width, height)
    }

    override fun onDrawFrame(glUnused: GL10?) {
        val now = System.nanoTime()
        val deltaTime = if (lastFrameNanos != 0L) (now - lastFrameNanos) / 1_000_000_000f else 0f
        lastFrameNanos = now

        scene.gameLoop?.invoke(deltaTime)
        // Puja a GPU qualsevol model que s'haja afegit des de l'últim frame
        uploadPending()

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glUseProgram(programId)

        val vp = scene.camera.viewProjectionMatrix()

        // Dibuixar cada model
        scene.getModels().forEach { model ->
            // Assegura que el model té VBO/EBO/textura carregats a GPU
            ensureBuffers(model)

            // MVP = Projection × View × World
            // worldMatrix() ja inclou la jerarquia (parent × local)
//            Matrix.multiplyMM(mvpMatrix, 0, vp, 0, model.worldMatrix(), 0)
//            GLES30.glUniformMatrix4fv(mvpLocation, 1, false, mvpMatrix, 0)


            // Passar la matriu de model sola (per transformar normals a world space)
            // worldMatrix() torna un FloatArray(16) nou cada vegada — guarda-la per no calcular-la dos cops
            val worldMat = model.worldMatrix()
            Matrix.multiplyMM(mvpMatrix, 0, vp, 0, worldMat, 0)
            GLES30.glUniformMatrix4fv(mvpLocation,   1, false, mvpMatrix, 0)
            GLES30.glUniformMatrix4fv(modelLocation, 1, false, worldMat,  0)

            // Posició de la llum en world space (fixa, pots canviar-la)
            GLES30.glUniform3f(lightPosLocation,   5f, 10f, 5f)
            // Color de la llum (blanc)
            GLES30.glUniform3f(lightColorLocation, 1f,  1f, 1f)

            // Add texture
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, model.textureId)
            GLES30.glUniform1i(textureLocation, 0)  // Li diem al shader que "uTexture" llegesca de la unitat 0

            GLES30.glBindVertexArray(model.vao)

            val indices = model.indexCount
            if (indices != null) {
                // Dibuix amb índexs (EBO): reutilitza vèrtexs compartits
                GLES30.glDrawElements(GLES30.GL_TRIANGLES, indices, GLES30.GL_UNSIGNED_INT, 0)
            } else {
                // Dibuix sense índexs: vèrtexs consecutius
                GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, model.vertexCount)
            }
        }
        GLES30.glBindVertexArray(0)
    }

    private fun uploadPending() {
        if (!glReady) return

        val pending = scene.consumePendingUploads()
        pending.forEach { ensureBuffers(it) }
    }

    private fun ensureBuffers(model: Model) {
        if (!glReady) return
        if (model.vao != 0) return  // si ja pujat, no cal fer res -> eixim

        val vao = IntArray(1)
        val vbo = IntArray(1)
        val ebo = IntArray(1)

        GLES30.glGenVertexArrays(1, vao, 0)
        GLES30.glGenBuffers(1, vbo, 0)

        // Lligar el VAO: a partir d'ara tot el que configurem queda guardat en ell
        GLES30.glBindVertexArray(vao[0])
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo[0])

        // Copiar els vèrtexs de RAM (CPU) a VRAM (GPU)
        val vertexBuffer = java.nio.ByteBuffer
            .allocateDirect(model.vertices.size * Float.SIZE_BYTES)
            .order(java.nio.ByteOrder.nativeOrder())
            .asFloatBuffer()
        vertexBuffer.put(model.vertices).position(0)

        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            model.vertices.size * Float.SIZE_BYTES,
            vertexBuffer,
            GLES30.GL_STATIC_DRAW   // les dades no canviaran (model estàtic)
        )

        // stride = bytes entre l'inici d'un vèrtex i el següent
        // Cada vèrtex: [X,Y,Z, NX,NY,NZ, U,V] = 8 floats × 4 bytes = 32 bytes
        val stride = Model.FLOATS_PER_VERTEX * Float.SIZE_BYTES

        // location 0 → posició (3 floats, offset 0 bytes)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)

        // location 1 → normal (3 floats, offset 12 bytes = 3 floats × 4)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * Float.SIZE_BYTES)

        // location 2 → UV (2 floats, offset 24 bytes = 6 floats × 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * Float.SIZE_BYTES)

        // EBO (índexs)
        val indices = model.indices
        val indexCount = indices?.size
        val eboId: Int? = if (indices != null) {
            GLES30.glGenBuffers(1, ebo, 0)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ebo[0])
            val indexBuffer = java.nio.ByteBuffer
                .allocateDirect(indices.size * Int.SIZE_BYTES)
                .order(java.nio.ByteOrder.nativeOrder())
                .asIntBuffer()
            indexBuffer.put(indices).position(0)
            GLES30.glBufferData(
                GLES30.GL_ELEMENT_ARRAY_BUFFER,
                indices.size * Int.SIZE_BYTES,
                indexBuffer,
                GLES30.GL_STATIC_DRAW
            )
            ebo[0]
        } else null

        // Deslligar el VAO (bona pràctica: evita modificacions accidentals)
        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        // Guardar els handles al model
        model.vao = vao[0]
        model.vbo = vbo[0]
        model.ebo = eboId
        model.vertexCount = model.vertices.size / Model.FLOATS_PER_VERTEX
        model.indexCount = indexCount

        // Textura: es carrega aquí (dins del GL thread) perquè glGenTextures necessita context GL actiu
        if (model.texturePath.isNotEmpty() && model.textureId == 0) {
            model.textureId = loadTexture(model.texturePath)
        }
    }

    private fun loadTexture(assetPath: String): Int {
        val texIds = IntArray(1)
        GLES30.glGenTextures(1, texIds, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texIds[0])

        // Filtrat: GL_LINEAR_MIPMAP_LINEAR = trilineal (suau a totes les distàncies)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        // Wrapping: si UV > 1.0, la textura es repeteix
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)

        // Carregar la imatge des d'assets/ com a Bitmap d'Android
        val bitmap = BitmapFactory.decodeStream(context.assets.open(assetPath))
        // GLUtils.texImage2D és la forma Android de cridar glTexImage2D amb un Bitmap
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        // Generar mipmaps (versions reduïdes per a quan el model es veu de lluny)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        bitmap.recycle()    // alliberar memòria RAM; ja no cal, la còpia és a VRAM

        return texIds[0]
    }

    fun release() {
        if (!glReady) return

        scene.getModels().forEach { model ->
            if (model.vao != 0) GLES30.glDeleteVertexArrays(1, intArrayOf(model.vao), 0)
            if (model.vbo != 0) GLES30.glDeleteBuffers(1, intArrayOf(model.vbo), 0)
            model.ebo?.let { GLES30.glDeleteBuffers(1, intArrayOf(it), 0) }
            model.resetHandles()
        }
        if (programId != 0) {
            GLES30.glDeleteProgram(programId)
            programId = 0
        }
        glReady = false
    }

    private fun buildProgram(): Int {
        val vertexShader = compileShader(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER_CODE)
        val fragmentShader = compileShader(GLES30.GL_FRAGMENT_SHADER, FRAGMENT_SHADER_CODE)

        val program = GLES30.glCreateProgram()
        if (program == 0) error("Could not create GL program")

        GLES30.glAttachShader(program, vertexShader)
        GLES30.glAttachShader(program, fragmentShader)
        GLES30.glLinkProgram(program)

        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            val info = GLES30.glGetProgramInfoLog(program)
            GLES30.glDeleteProgram(program)
            error("Program link failed: $info")
        }

        GLES30.glDeleteShader(vertexShader)
        GLES30.glDeleteShader(fragmentShader)

        // Obtenim les ubicacions dels uniforms USANT "program" (variable local)
        mvpLocation = GLES30.glGetUniformLocation(program, "uMVP")
        textureLocation = GLES30.glGetUniformLocation(program, "uTexture")
        modelLocation      = GLES30.glGetUniformLocation(program, "uModel")
        lightPosLocation   = GLES30.glGetUniformLocation(program, "uLightPos")
        lightColorLocation = GLES30.glGetUniformLocation(program, "uLightColor")

        if (mvpLocation == -1) error("Could not find uniform uMVP")


        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        if (shader == 0) error("Could not create shader ($type)")

        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)

        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val info = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            error("Shader compile failed ($type): $info")
        }
        return shader
    }

    companion object {
        // ── Vertex Shader ─────────────────────────────────────────────────────
        // S'executa una vegada per cada vèrtex.
        // Rep posició, normal i UV des del VBO (per atribut).
        // Passa les UV interpolades al fragment shader.
        private const val VERTEX_SHADER_CODE =
            """#version 300 es

                layout (location = 0) in vec3 aPosition; //posició del vèrtex
                layout (location = 1) in vec3 aNormal;   // normal (no s'usa ara, per a il·luminació futura)
                layout (location = 2) in vec2 aTexCoord;  // coordenades UV

                uniform mat4 uMVP;   // Model × View × Projection
                uniform mat4 uModel; // per transformar posició i normal a world space
                
                out vec2 vTexCoord;  // passa les UV al fragment shader (s'interpola entre vèrtexs)
                out vec3 vNormal;    // normal en world space → al fragment shader
                out vec3 vFragPos;   // posició del fragment en world space → al fragment shader

                void main() {
                    gl_Position = uMVP * vec4(aPosition, 1.0);
                    
                    // Transformem la normal a world space
                    // mat3(uModel) agafa els 3x3 de rotació+escala (ignora la translació)
                    vNormal  = mat3(uModel) * aNormal;
                
                    // Posició del vèrtex en world space (per calcular la direcció a la llum)
                    vFragPos = vec3(uModel * vec4(aPosition, 1.0));
    
                    vTexCoord = aTexCoord;
                }
            """

        // ── Fragment Shader ───────────────────────────────────────────────────
        // S'executa una vegada per cada fragment (pixel candidat).
        // Llegeix el color de la textura en la posició UV interpolada.
        private const val FRAGMENT_SHADER_CODE =
            """#version 300 es
                precision mediump float;

                in vec2 vTexCoord;          // UV interpolades des del vertex shader
                in vec3 vNormal;
                in vec3 vFragPos;
                
                uniform sampler2D uTexture; // la textura (unitat 0)
                uniform vec3 uLightPos;    // posició de la llum en world space
                uniform vec3 uLightColor;  // color de la llu
                
                out vec4 fragColor;

                void main() {
                    // 1. Normal normalitzada (la interpolació pot haver-la deformat lleugerament)
                    vec3 N = normalize(vNormal);
                
                    // 2. Direcció des del fragment cap a la llum
                    vec3 L = normalize(uLightPos - vFragPos);
                
                    // 3. Lambert: com d'alineats estan N i L
                    //    dot(N,L) = 1 si apunten igual (llum de front), 0 si perpendicular, <0 si darrere
                    //    max(..., 0.0) elimina valors negatius (cares en l'ombra no reben llum directa)
                    float diff = max(dot(N, L), 0.0);
                
                    // 4. Color base de la textura
                    vec3 texColor = texture(uTexture, vTexCoord).rgb;
                
                    // 5. Llum ambient: un mínim de llum per a que les zones en ombra no siguen negres
                    vec3 ambient  = 0.2 * texColor;
                
                    // 6. Llum difusa: el color de la textura modulat per la intensitat Lambert
                    vec3 diffuse  = diff * uLightColor * texColor;

                    // fragColor = texture(uTexture, vTexCoord); // antiga manera de mostrar la textura
                    fragColor = vec4(ambient + diffuse, 1.0);  // mostra el valor Lambert pur en escala de grisos
                }
            """
    }
}
